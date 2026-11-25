import { createHttpGameApi } from './client';
import { createDemoSessionApi, createPlayerSessionApi, getBrowserStorage, getPlayerSessionToken } from './session';
import type { PlayerSessionApi } from './session';
import type { GameApi } from './types';

export const useLocalFixtures =
    import.meta.env.DEV && new URLSearchParams(window.location.search).get('mock') === '1';

let api: Promise<GameApi> | undefined;
let sessions: PlayerSessionApi | undefined;

function getDemoStorage(): Storage | undefined {
    try {
        return window.sessionStorage;
    } catch {
        return undefined;
    }
}

export function getGameApi(): Promise<GameApi> {
    api ??= useLocalFixtures
        ? import('../mocks/mockGameApi')
            .then(({ createMockGameApi }) => createMockGameApi(getDemoStorage()))
            .catch((error: unknown) => {
                api = undefined;
                throw error;
            })
        : Promise.resolve(createHttpGameApi(fetch, getPlayerSessionToken));

    return api;
}

export function getPlayerSessionsApi(): PlayerSessionApi {
    sessions ??= useLocalFixtures
        ? createDemoSessionApi(getDemoStorage())
        : createPlayerSessionApi(fetch, getBrowserStorage());
    return sessions;
}
