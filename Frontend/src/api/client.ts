import type { CommandResult, GameApi, GameView } from './types';

export class GameRequestError extends Error {
  constructor(publicStatus: number, message: string) {
    super(message);
    this.status = publicStatus;
  }

  readonly status: number;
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

function isGameView(value: unknown): value is GameView {
  if (!isRecord(value)) return false;
  const { location, directions, gameTime } = value;

  return (
      isRecord(location) &&
      typeof location.name === 'string' &&
      typeof location.description === 'string' &&
      isRecord(directions) &&
      ['north', 'east', 'south', 'west'].every((key) => typeof directions[key] === 'string') &&
      isRecord(gameTime) &&
      typeof gameTime.day === 'number' &&
      Number.isInteger(gameTime.day) &&
      gameTime.day >= 1 &&
      typeof gameTime.time === 'string' &&
      /^(?:[01][0-9]|2[0-3]):[0-5][0-9]$/.test(gameTime.time)
      && (value.objects === undefined || (Array.isArray(value.objects) && value.objects.every(isVisibleEntity)))
      && (value.npcs === undefined || (Array.isArray(value.npcs) && value.npcs.every(isVisibleEntity)))
      && (value.interactions === undefined || (Array.isArray(value.interactions) && value.interactions.every((item) => typeof item === 'string')))
      && (value.players === undefined || (Array.isArray(value.players) && value.players.every(isVisiblePlayer)))
  );
}

function isCommandResult(value: unknown): value is CommandResult {
  if (!isRecord(value) || typeof value.message !== 'string') return false;

  if (value.status === 'ok') {
    const validPresentation = value.presentation === undefined || (
        isRecord(value.presentation) && (
          ((value.presentation.type === 'text' || value.presentation.type === 'ai') &&
            typeof value.presentation.text === 'string') ||
          (value.presentation.type === 'object' && isVisibleEntity(value.presentation.object)) ||
          (value.presentation.type === 'animation' && typeof value.presentation.animation === 'string')
        )
    );
    return isGameView(value.view) && validPresentation;
  }
  return value.status === 'rejected' && typeof value.code === 'string';
}

async function decode<T>(
    response: Response,
    isExpected: (value: unknown) => value is T,
): Promise<T> {
  if (!response.ok && response.status !== 400) {
    throw new GameRequestError(response.status, 'Game request failed.');
  }

  const payload: unknown = await response.json();
  if (!response.ok) {
    const message =
        isRecord(payload) &&
        payload.code === 'INVALID_REQUEST' &&
        typeof payload.message === 'string'
            ? payload.message
            : '';
    throw new GameRequestError(response.status, message);
  }

  if (!isExpected(payload)) throw new Error('Unexpected game response.');
  return payload;
}

export function createHttpGameApi(request: typeof fetch = fetch): GameApi {
  return {
    async getView(signal) {
      const response = await request('/api/game/view', {
        headers: { Accept: 'application/json' },
        cache: 'no-store',
        signal,
      });
      return decode(response, isGameView);
    },
    async sendCommand(command, signal) {
      const response = await request('/api/game/commands', {
        method: 'POST',
        headers: { Accept: 'application/json', 'Content-Type': 'application/json' },
        body: JSON.stringify({ text: command.text }),
        signal,
      });
      return decode(response, isCommandResult);
    },
  };
}
