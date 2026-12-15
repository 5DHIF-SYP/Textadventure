import { viewDeadlineMs, withinRequestDeadline } from './requestDeadline';
import { ApiRequestError, logApiFailure, logApiResponse } from './diagnostics';

export interface PlayerSession {
    playerName: string;
    guest?: boolean;
    admin?: boolean;
}

export interface SchoolCredentials {
    username: string;
    password: string;
}

export interface PlayerSessionApi {
    getCurrent(signal?: AbortSignal): Promise<PlayerSession | null>;
    create(playerName: string, signal?: AbortSignal): Promise<PlayerSession>;
    signIn?(credentials: SchoolCredentials, playerName?: string, signal?: AbortSignal): Promise<PlayerSession>;
    initialize?(signal?: AbortSignal): Promise<void>;
    logout?(): Promise<void>;
}

export class SessionRequestError extends ApiRequestError {
    readonly status: number;

    constructor(message: string, status: number, code?: string, endpoint = 'POST /api/sessions') {
        super({ endpoint, status, ...(code ? { code } : {}) }, message);
        this.name = 'SessionRequestError';
        this.status = status;
    }

    get code(): string | undefined { return this.details.code; }
}

const tokenKey = 'textadventure-player-session-token';
const nameKey = 'textadventure-player-session-name';
const guestTokens = new WeakMap<Storage, string>();
let guestTokenWithoutStorage: string | undefined;
export const demoLocationKey = 'textadventure-mock-location';

function clearSession(storage?: Storage) {
    if (storage) guestTokens.delete(storage);
    else guestTokenWithoutStorage = undefined;
    try {
        storage?.removeItem(tokenKey);
        storage?.removeItem(nameKey);
    } catch {
        // The game can still return to the welcome screen if storage is blocked.
    }
}

export function getBrowserStorage(): Storage | undefined {
    try {
        return globalThis.sessionStorage;
    } catch {
        return undefined;
    }
}

export function getPlayerSessionToken(storage = getBrowserStorage()): string | undefined {
    try {
        return guestToken(storage) ?? storage?.getItem(tokenKey) ?? undefined;
    } catch {
        return undefined;
    }
}

function guestToken(storage?: Storage): string | undefined {
    return storage ? guestTokens.get(storage) : guestTokenWithoutStorage;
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

async function errorCodeFrom(response: Response): Promise<string | undefined> {
    const payload = await readJson(response.clone());
    return isRecord(payload) && typeof payload.code === 'string' ? payload.code : undefined;
}

export function createPlayerSessionApi(
    request: typeof fetch = fetch,
    storage = getBrowserStorage(),
): PlayerSessionApi {
    async function open(path: string, payload: object, callerSignal: AbortSignal | undefined, guest: boolean): Promise<PlayerSession> {
        const endpoint = `POST ${path}`;
        let response: Response;
        try {
            response = await withinRequestDeadline(callerSignal, viewDeadlineMs, (signal) => request(path, {
                method: 'POST',
                headers: { Accept: 'application/json', 'Content-Type': 'application/json' },
                body: JSON.stringify(payload),
                cache: 'no-store',
                signal,
            }));
        } catch (error) {
            logApiFailure(endpoint, error);
            throw error;
        }
        const code = response.ok ? undefined : await errorCodeFrom(response);
        logApiResponse(endpoint, response.status, code);
        if (!response.ok) throw new SessionRequestError('Unable to start the player session.', response.status, code, endpoint);
        const issued: unknown = await readJson(response);
        const name = playerNameFrom(issued);
        if (!name || !isRecord(issued) || typeof issued.token !== 'string' || !issued.token) {
            throw new Error('Unexpected player session response.');
        }
        callerSignal?.throwIfAborted();
        if (guest) {
            clearSession(storage);
            if (storage) guestTokens.set(storage, issued.token);
            else guestTokenWithoutStorage = issued.token;
            return { playerName: name, guest: true };
        }
        storage?.setItem(tokenKey, issued.token);
        storage?.setItem(nameKey, name);
        return { playerName: name, ...(issued.admin === true ? { admin: true } : {}) };
    }

    return {
        async logout() {
            const token = getPlayerSessionToken(storage);
            clearSession(storage);
            if (!token) return;
            const endpoint = 'DELETE /api/sessions/current';
            try {
                await withinRequestDeadline(undefined, viewDeadlineMs, async (signal) => {
                    const response = await request('/api/sessions/current', {
                        method: 'DELETE', headers: { Authorization: `Bearer ${token}` }, keepalive: true, signal,
                    });
                    logApiResponse(endpoint, response.status);
                });
            } catch (error) {
                logApiFailure(endpoint, error);
            }
        },
        async initialize(callerSignal) {
            const token = getPlayerSessionToken(storage);
            if (!token) throw new Error('A player session is required.');
            return withinRequestDeadline(callerSignal, viewDeadlineMs, async (signal) => {
                let response: Response;
                try {
                    response = await request('/api/game/start', {
                        method: 'POST', headers: { Accept: 'application/json', Authorization: `Bearer ${token}` },
                        cache: 'no-store', signal,
                    });
                } catch (error) {
                    logApiFailure('POST /api/game/start', error);
                    throw error;
                }
                const code = response.ok ? undefined : await errorCodeFrom(response);
                logApiResponse('POST /api/game/start', response.status, code);
                if (!response.ok) throw new SessionRequestError('Unable to initialize the player.', response.status, code, 'POST /api/game/start');
            });
        },
        async getCurrent(signal) {
            const token = getPlayerSessionToken(storage);
            if (!token) return null;

            let response: Response;
            try {
                response = await request('/api/sessions/current', {
                    headers: { Accept: 'application/json', Authorization: `Bearer ${token}` },
                    cache: 'no-store',
                    signal,
                });
            } catch (error) {
                logApiFailure('GET /api/sessions/current', error);
                throw error;
            }
            const code = response.ok ? undefined : await errorCodeFrom(response);
            logApiResponse('GET /api/sessions/current', response.status, code);
            if (response.status === 401 || response.status === 404) {
                clearSession(storage);
                return null;
            }
            if (!response.ok) throw new SessionRequestError('Unable to restore the player session.', response.status, code, 'GET /api/sessions/current');

            const current = await readJson(response);
            const name = playerNameFrom(current);
            if (!name) throw new Error('Unexpected player session response.');
            if (token === guestToken(storage)) return { playerName: name, guest: true };
            storage?.setItem(nameKey, name);
            return { playerName: name, ...(isRecord(current) && current.admin === true ? { admin: true } : {}) };
        },
        create(playerName, signal) {
            return open('/api/sessions', { playerName }, signal, true);
        },
        async signIn(credentials, playerName, signal) {
            //const { protocol, hostname } = globalThis.location;
            /*if (protocol !== 'https:' && hostname !== 'localhost' && hostname !== '127.0.0.1' && hostname !== '[::1]') {
                throw new SessionRequestError('School sign-in requires HTTPS.', 0, 'SCHOOL_LOGIN_REQUIRES_HTTPS');
            }*/
            if (!storage) throw new SessionRequestError('Browser session storage is unavailable.', 0, 'SCHOOL_SESSION_STORAGE_REQUIRED');
            // Detect blocked storage before contacting LDAP.
            storage.removeItem(tokenKey);
            return open('/api/sessions/school', { ...credentials, playerName }, signal, false);
        },
    };
}

export function createDemoSessionApi(storage = getBrowserStorage()): PlayerSessionApi {
    return {
        async logout() {
            try {
                storage?.removeItem(nameKey);
                storage?.removeItem(demoLocationKey);
            } catch {
                // Demo signup also supports unavailable storage.
            }
        },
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
