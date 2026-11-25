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
});
