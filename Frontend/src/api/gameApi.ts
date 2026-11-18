import { createHttpGameApi } from './client';
import type { GameApi } from './types';

export const useLocalFixtures =
    import.meta.env.DEV && new URLSearchParams(window.location.search).get('mock') === '1';

let api: Promise<GameApi> | undefined;

export function getGameApi(): Promise<GameApi> {
    api ??= useLocalFixtures
        ? import('../mocks/mockGameApi').then(({ createMockGameApi }) =>
            createMockGameApi(window.sessionStorage),
        )
        : Promise.resolve(createHttpGameApi());

    return api;
}
