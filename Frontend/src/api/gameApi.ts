import { createHttpGameApi } from './client';
import type { GameApi } from './types';

export const useLocalFixtures =
    import.meta.env.DEV && new URLSearchParams(window.location.search).get('mock') === '1';

let api: Promise<GameApi> | undefined;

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
        : Promise.resolve(createHttpGameApi());

    return api;
}
