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
