import { commandDeadlineMs, viewDeadlineMs, withinRequestDeadline } from './requestDeadline.ts';
import type { CommandDetails, CommandResult, DebugLocation, GameApi, GameView } from './types';
import type { InventoryView } from '../game/inventory';
import { ApiRequestError, logApiFailure, logApiResponse } from './diagnostics';

const commandRejectionsWithoutBody = new Map([
  [401, 'AUTHENTICATION_REQUIRED'],
  [403, 'ACCESS_DENIED'],
  [429, 'RATE_LIMITED'],
]);

export class GameRequestError extends ApiRequestError {
  readonly status: number;

  constructor(status: number, statusText = '', code?: string, endpoint = 'GET /api/game/view') {
    super({ endpoint, status, ...(code ? { code } : {}) }, statusText || 'Game request failed.');
    this.name = 'GameRequestError';
    this.status = status;
  }

  get code(): string | undefined { return this.details.code; }
}

function isRecord(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function isVisibleEntity(value: unknown): boolean {
  return isRecord(value) && typeof value.name === 'string' &&
    (value.description === undefined || typeof value.description === 'string') &&
    (value.ascii === undefined || typeof value.ascii === 'string');
}

function isVisiblePlayer(value: unknown): boolean {
  return isRecord(value) && typeof value.name === 'string' &&
    (value.description === undefined || typeof value.description === 'string');
}

function isDebugLocation(value: unknown): value is DebugLocation {
  return isRecord(value) && typeof value.worldKey === 'string' && typeof value.roomKey === 'string' &&
      typeof value.tileKey === 'string' && (value.roomName === undefined || typeof value.roomName === 'string') &&
      [value.x, value.y, value.z].every((coordinate) => Number.isInteger(coordinate));
}

function isMapPosition(value: unknown): boolean {
  return isRecord(value) && [value.x, value.y, value.z].every((coordinate) => Number.isSafeInteger(coordinate));
}

function isGameView(value: unknown): value is GameView {
  if (!isRecord(value)) return false;
  const { location, directions, gameTime } = value;

  return (
      isRecord(location) &&
      typeof location.name === 'string' &&
      typeof location.description === 'string' &&
      (location.position === undefined || isMapPosition(location.position)) &&
      (directions === undefined || (isRecord(directions) &&
      Object.entries(directions).every(([key, description]) =>
        ['north', 'east', 'south', 'west'].includes(key) && typeof description === 'string'))) &&
      (gameTime === undefined || (isRecord(gameTime) &&
      typeof gameTime.day === 'number' &&
      Number.isInteger(gameTime.day) &&
      gameTime.day >= 1 &&
      typeof gameTime.time === 'string' &&
      /^(?:[01][0-9]|2[0-3]):[0-5][0-9]$/.test(gameTime.time) &&
      (gameTime.date === undefined || (typeof gameTime.date === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(gameTime.date))))) &&
      (value.objects === undefined || (Array.isArray(value.objects) && value.objects.every(isVisibleEntity))) &&
      (value.npcs === undefined || (Array.isArray(value.npcs) && value.npcs.every(isVisibleEntity))) &&
      (value.interactions === undefined || (Array.isArray(value.interactions) && value.interactions.every((item) => typeof item === 'string'))) &&
      (value.players === undefined || (Array.isArray(value.players) && value.players.every(isVisiblePlayer)))
  );
}

function isCommandResult(value: unknown): value is CommandResult {
  if (!isRecord(value) || typeof value.message !== 'string') return false;

  if (value.status === 'ok') {
    return isGameView(value.view) &&
      (value.inventory === undefined || isInventoryView(value.inventory)) &&
      (value.result === undefined || isCommandDetails(value.result));
  }
  return value.status === 'rejected' && typeof value.code === 'string' && value.inventory === undefined;
}

function isNonnegativeWeight(value: unknown): value is number {
  return typeof value === 'number' && Number.isFinite(value) && value >= 0;
}

function isInventoryView(value: unknown): value is InventoryView {
  return isRecord(value) && isNonnegativeWeight(value.weightKg) &&
    isNonnegativeWeight(value.capacityKg) && value.capacityKg > 0 &&
    Array.isArray(value.items) && value.items.every((item: unknown) =>
      isRecord(item) &&
      typeof item.key === 'string' && item.key.trim().length > 0 &&
      typeof item.name === 'string' && item.name.trim().length > 0 &&
      typeof item.amount === 'number' && Number.isInteger(item.amount) && item.amount > 0 &&
      isNonnegativeWeight(item.weightKg));
}

function isCommandDetails(value: unknown): value is CommandDetails {
  if (!isRecord(value)) return false;

  switch (value.kind) {
    case 'active-quests':
      return Array.isArray(value.quests) && value.quests.every((quest: unknown) =>
        isRecord(quest) && typeof quest.title === 'string' && Array.isArray(quest.objectives) &&
        quest.objectives.every((objective: unknown) => typeof objective === 'string'));
    case 'game-time':
      return isRecord(value.gameTime) && typeof value.gameTime.date === 'string' &&
        typeof value.gameTime.time === 'string';
    default:
      return false;
  }
}

async function decode<T>(
    response: Response,
    isExpected: (value: unknown) => value is T,
    endpoint: string,
): Promise<T> {
  if (!response.ok) {
    const failure: unknown = await response.clone().json().catch(() => undefined);
    const code = isRecord(failure) && typeof failure.code === 'string' ? failure.code : undefined;
    logApiResponse(endpoint, response.status, code);
    throw new GameRequestError(response.status, response.statusText, code, endpoint);
  }

  const payload: unknown = await response.json().catch(() => undefined);
  if (!isExpected(payload)) {
    logApiResponse(endpoint, response.status, 'INVALID_RESPONSE');
    throw new Error('Unexpected game response.');
  }
  logApiResponse(endpoint, response.status);
  return payload;
}

async function decodeCommand(response: Response): Promise<CommandResult> {
  const rejectionCode = commandRejectionsWithoutBody.get(response.status);
  if (rejectionCode) {
    logApiResponse('POST /api/game/commands', response.status, rejectionCode);
    return { status: 'rejected', code: rejectionCode, message: '' };
  }

  if ([400, 409, 500, 501, 503].includes(response.status)) {
    const payload: unknown = await response.json().catch(() => undefined);
    if (isCommandResult(payload) && payload.status === 'rejected') {
      logApiResponse('POST /api/game/commands', response.status, payload.code);
      return payload;
    }

    if (isRecord(payload) && payload.status === 'error' && typeof payload.code === 'string' &&
      typeof payload.message === 'string') {
      logApiResponse('POST /api/game/commands', response.status, payload.code);
      return { status: 'rejected', code: payload.code, message: payload.message };
    }

    const fallbackCode = response.status === 400 ? 'INVALID_REQUEST' : response.status === 501 ? 'COMMANDS_UNAVAILABLE' : undefined;
    logApiResponse('POST /api/game/commands', response.status, fallbackCode);
    if (response.status !== 400 && response.status !== 501) {
      throw new GameRequestError(response.status, response.statusText, undefined, 'POST /api/game/commands');
    }

    return {
      status: 'rejected',
      code: response.status === 400 ? 'INVALID_REQUEST' : 'COMMANDS_UNAVAILABLE',
      message: isRecord(payload) && typeof payload.message === 'string' ? payload.message : '',
    };
  }

  return decode(response, isCommandResult, 'POST /api/game/commands');
}

export function createHttpGameApi(
    request: typeof fetch = fetch,
    getSessionToken?: () => string | undefined,
): GameApi {
  function requestHeaders(): Record<string, string> {
    const token = getSessionToken?.();
    return token ? { Accept: 'application/json', Authorization: `Bearer ${token}` } : { Accept: 'application/json' };
  }

  return {
    getView(callerSignal) {
      return withinRequestDeadline(callerSignal, viewDeadlineMs, async (signal) => {
        let response: Response;
        try {
          response = await request('/api/game/view', {
            headers: requestHeaders(),
            cache: 'no-store',
            signal,
          });
        } catch (error) {
          logApiFailure('GET /api/game/view', error);
          throw error;
        }
        return decode(response, isGameView, 'GET /api/game/view');
      });
    },
    getDebugLocation(callerSignal) {
      return withinRequestDeadline(callerSignal, viewDeadlineMs, async (signal) => {
        let response: Response;
        try {
          response = await request('/api/debug/location', {
            headers: requestHeaders(),
            cache: 'no-store',
            signal,
          });
        } catch (error) {
          logApiFailure('GET /api/debug/location', error);
          throw error;
        }
        return decode(response, isDebugLocation, 'GET /api/debug/location');
      });
    },
    sendCommand(command, callerSignal) {
      return withinRequestDeadline(callerSignal, commandDeadlineMs, async (signal) => {
        let response: Response;
        try {
          response = await request('/api/game/commands', {
            method: 'POST',
            headers: { ...requestHeaders(), 'Content-Type': 'application/json' },
            body: JSON.stringify({ text: command.text }),
            signal,
          });
        } catch (error) {
          logApiFailure('POST /api/game/commands', error);
          throw error;
        }
        return decodeCommand(response);
      });
    },
  };
}
