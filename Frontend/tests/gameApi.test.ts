// @vitest-environment jsdom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

beforeEach(() => {
    vi.resetModules();
    window.history.replaceState(null, '', '/?mock=1');
});

afterEach(() => {
    vi.restoreAllMocks();
    window.history.replaceState(null, '', '/');
});

describe('Local demo loading (E13-01)', () => {
    it('works in memory when the browser denies access to sessionStorage', async () => {
        vi.spyOn(window, 'sessionStorage', 'get').mockImplementation(() => {
            throw new DOMException('Storage denied', 'SecurityError');
        });
        const { getGameApi } = await import('../src/api/gameApi');
        const api = await getGameApi();

        await expect(api.sendCommand({ text: 'go north' })).resolves.toMatchObject({
            status: 'ok',
            view: { location: { name: 'Main Corridor' } },
        });
    });

    it('retries a failed demo startup and reuses the successful startup', async () => {
        const demo = await import('../src/mocks/mockGameApi');
        const initialize = vi.spyOn(demo, 'createMockGameApi').mockImplementationOnce(() => {
            throw new Error('Temporary demo startup failure');
        });
        const { getGameApi } = await import('../src/api/gameApi');

        const failedAttempt = getGameApi();
        expect(getGameApi()).toBe(failedAttempt);
        await expect(failedAttempt).rejects.toThrow('Temporary demo startup failure');

        const retry = getGameApi();
        expect(retry).not.toBe(failedAttempt);
        const api = await retry;
        expect(getGameApi()).toBe(retry);
        expect(initialize).toHaveBeenCalledTimes(2);
        await expect(api.getView()).resolves.toMatchObject({ location: { name: 'Entrance Hall' } });
    });
});
