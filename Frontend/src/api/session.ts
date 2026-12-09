import { viewDeadlineMs, withinRequestDeadline } from './requestDeadline';

export interface PlayerSession {
    playerName: string;
}

export interface PlayerSessionApi {
    getCurrent(signal?: AbortSignal): Promise<PlayerSession | null>;
    create(playerName: string, signal?: AbortSignal): Promise<PlayerSession>;
    initialize?(signal?: AbortSignal): Promise<void>;
}

export class SessionRequestError extends Error {
    readonly status: number;

    constructor(message: string, status: number) {
        super(message);
        this.status = status;
    }
}

const tokenKey = 'textadventure-player-session-token';
const nameKey = 'textadventure-player-session-name';

export function getBrowserStorage(): Storage | undefined {
    try {
        return globalThis.sessionStorage;
    } catch {
        return undefined;
    }
}

export function getPlayerSessionToken(storage = getBrowserStorage()): string | undefined {
    try {
        return storage?.getItem(tokenKey) ?? undefined;
    } catch {
        return undefined;
    }
}

function isRecord(value: unknown): value is Record<string, unknown> {
    return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function playerNameFrom(value: unknown): string | undefined {
    if (!isRecord(value) || !isRecord(value.player) || typeof value.player.playerName !== 'string') return undefined;
    return value.player.playerName;
}

async function readJson(response: Response): Promise<unknown> {
    try {
        return await response.json();
    } catch {
        return undefined;
    }
}

export function createPlayerSessionApi(
    request: typeof fetch = fetch,
    storage = getBrowserStorage(),
): PlayerSessionApi {
    return {
        async initialize(callerSignal) {
            const token = getPlayerSessionToken(storage);
            if (!token) throw new Error('A player session is required.');
            return withinRequestDeadline(callerSignal, viewDeadlineMs, async (signal) => {
                const response = await request('/api/game/start', {
                    method: 'POST', headers: { Accept: 'application/json', Authorization: `Bearer ${token}` },
                    cache: 'no-store', signal,
                });
                if (!response.ok) throw new SessionRequestError('Unable to initialize the player.', response.status);
            });
        },
        async getCurrent(signal) {
            const token = getPlayerSessionToken(storage);
            if (!token) return null;

            const response = await request('/api/sessions/current', {
                headers: { Accept: 'application/json', Authorization: `Bearer ${token}` },
                cache: 'no-store',
                signal,
            });
            if (response.status === 401 || response.status === 404) {
                try {
                    storage?.removeItem(tokenKey);
                    storage?.removeItem(nameKey);
                } catch {
                    // The expired credential will still be rejected by the server.
                }
                return null;
            }
            if (!response.ok) throw new SessionRequestError('Unable to restore the player session.', response.status);

            const name = playerNameFrom(await readJson(response));
            if (!name) throw new Error('Unexpected player session response.');
            storage?.setItem(nameKey, name);
            return { playerName: name };
        },
        async create(playerName, signal) {
            if (!storage) throw new Error('Browser session storage is unavailable.');
            const response = await request('/api/sessions', {
                method: 'POST',
                headers: { Accept: 'application/json', 'Content-Type': 'application/json' },
                body: JSON.stringify({ playerName }),
                signal,
            });
            if (!response.ok) throw new SessionRequestError('Unable to start the player session.', response.status);

            const issued: unknown = await readJson(response);
            const name = playerNameFrom(issued);
            if (!name || !isRecord(issued) || typeof issued.token !== 'string' || !issued.token) {
                throw new Error('Unexpected player session response.');
            }
            storage.setItem(tokenKey, issued.token);
            storage.setItem(nameKey, name);
            return { playerName: name };
        },
    };
}

export function createDemoSessionApi(storage = getBrowserStorage()): PlayerSessionApi {
    return {
        async getCurrent() {
            try {
                const playerName = storage?.getItem(nameKey);
                return playerName ? { playerName } : null;
            } catch {
                return null;
            }
        },
        async create(playerName) {
            try {
                storage?.setItem(nameKey, playerName);
            } catch {
                // Keep the demo usable when browser storage is unavailable.
            }
            return { playerName };
        },
    };
}
