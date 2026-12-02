import { afterEach, describe, expect, it, vi } from 'vitest';
import { createPlayerSessionApi } from '../src/api/session';

class MemoryStorage {
    private values = new Map<string, string>();
    getItem(key: string) { return this.values.get(key) ?? null; }
    setItem(key: string, value: string) { this.values.set(key, value); }
    removeItem(key: string) { this.values.delete(key); }
}

afterEach(() => vi.unstubAllGlobals());

describe('player sessions (E10-05, E10-07)', () => {
    it('enrolls the stored identity through POST without sending a player ID or resetting the token', async () => {
        const storage = new MemoryStorage();
        storage.setItem('textadventure-player-session-token', 'session-secret');
        const request = vi.fn<typeof fetch>().mockResolvedValue(new Response(null, { status: 204 }));
        const api = createPlayerSessionApi(request, storage as unknown as Storage);
        await api.initialize!();
        await api.initialize!();
        expect(request.mock.calls[0]).toEqual(['/api/game/start', {
            method: 'POST', headers: { Accept: 'application/json', Authorization: 'Bearer session-secret' },
            cache: 'no-store', signal: expect.any(AbortSignal),
        }]);
        expect(storage.getItem('textadventure-player-session-token')).toBe('session-secret');
    });
    it('retains the session for retry after enrollment failure and rejects missing credentials', async () => {
        const storage = new MemoryStorage();
        const request = vi.fn<typeof fetch>().mockResolvedValue(new Response(null, { status: 503 }));
        const api = createPlayerSessionApi(request, storage as unknown as Storage);
        await expect(api.initialize!()).rejects.toThrow('session is required');
        expect(request).not.toHaveBeenCalled();
        storage.setItem('textadventure-player-session-token', 'saved-token');
        await expect(api.initialize!()).rejects.toThrow('initialize');
        expect(storage.getItem('textadventure-player-session-token')).toBe('saved-token');
    });
    it('creates a server session and resumes it with the returned bearer token', async () => {
        const storage = new MemoryStorage();
        const request = vi.fn<typeof fetch>()
            .mockResolvedValueOnce(Response.json({
                player: { id: 'player-1', name: 'Ari' }, token: 'session-secret', expiresAt: '2026-12-01T12:00:00Z',
            }, { status: 201 }))
            .mockResolvedValueOnce(Response.json({
                player: { id: 'player-1', name: 'Ari' }, expiresAt: '2026-12-01T12:00:00Z',
            }));
        const sessions = createPlayerSessionApi(request, storage as unknown as Storage);

        await expect(sessions.create('Ari')).resolves.toEqual({ playerName: 'Ari' });
        await expect(sessions.getCurrent()).resolves.toEqual({ playerName: 'Ari' });
        expect(request.mock.calls.map(([url]) => url)).toEqual(['/api/sessions', '/api/sessions/current']);
        expect(request.mock.calls[0]?.[1]?.body).toBe(JSON.stringify({ playerName: 'Ari' }));
        expect(request.mock.calls[1]?.[1]?.headers).toEqual({
            Accept: 'application/json', Authorization: 'Bearer session-secret',
        });
    });

    it('clears an expired session token so the player can start a new session', async () => {
        const storage = new MemoryStorage();
        const request = vi.fn<typeof fetch>()
            .mockResolvedValueOnce(Response.json({
                player: { id: 'player-1', name: 'Ari' }, token: 'expired-token', expiresAt: '2026-12-01T12:00:00Z',
            }, { status: 201 }))
            .mockResolvedValueOnce(new Response(null, { status: 401 }));
        const sessions = createPlayerSessionApi(request, storage as unknown as Storage);
        await sessions.create('Ari');
        await expect(sessions.getCurrent()).resolves.toBeNull();
        await expect(sessions.getCurrent()).resolves.toBeNull();
        expect(request).toHaveBeenCalledTimes(2);
    });
});
