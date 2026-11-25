import type { CommandDetails, CommandResult, GameApi, GameView } from './types';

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
  );
}

function isCommandResult(value: unknown): value is CommandResult {
  if (!isRecord(value) || typeof value.message !== 'string') return false;

  if (value.status === 'ok') {
    return isGameView(value.view) && (value.result === undefined || isCommandDetails(value.result));
  }
  return value.status === 'rejected' && typeof value.code === 'string';
}

function isCommandDetails(value: unknown): value is CommandDetails {
  if (!isRecord(value)) return false;

  switch (value.kind) {
    case 'inventory': {
      const { inventory } = value;
      return isRecord(inventory) && Number.isFinite(inventory.weightKg) &&
        Number.isFinite(inventory.capacityKg) && Array.isArray(inventory.items) &&
        inventory.items.every((item: unknown) =>
          isRecord(item) && typeof item.name === 'string' && Number.isInteger(item.quantity));
    }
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
