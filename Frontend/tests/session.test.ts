import { afterEach, describe, expect, it, vi } from 'vitest';
import { createPlayerSessionApi, getPlayerSessionToken } from '../src/api/session';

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
                player: { id: 'player-1', playerName: 'Ari' }, token: 'session-secret', expiresAt: '2026-12-01T12:00:00Z',
            }, { status: 201 }))
            .mockResolvedValueOnce(Response.json({
                player: { id: 'player-1', playerName: 'Ari' }, expiresAt: '2026-12-01T12:00:00Z',
            }));
        const sessions = createPlayerSessionApi(request, storage as unknown as Storage);

        await expect(sessions.create('Ari')).resolves.toEqual({ playerName: 'Ari', guest: true });
        await expect(sessions.getCurrent()).resolves.toEqual({ playerName: 'Ari', guest: true });
        expect(getPlayerSessionToken(storage as unknown as Storage)).toBe('session-secret');
        expect(storage.getItem('textadventure-player-session-token')).toBeNull();
        expect(storage.getItem('textadventure-player-session-name')).toBeNull();
        await expect(createPlayerSessionApi(request, new MemoryStorage() as unknown as Storage).getCurrent()).resolves.toBeNull();
        expect(request.mock.calls.map(([url]) => url)).toEqual(['/api/sessions', '/api/sessions/current']);
        expect(request.mock.calls[0]?.[1]?.body).toBe(JSON.stringify({ playerName: 'Ari' }));
        expect(request.mock.calls[1]?.[1]?.headers).toEqual({
            Accept: 'application/json', Authorization: 'Bearer session-secret',
        });
    });

    it('accepts the exact backend session payload and stores its token (E10-05 regression)', async () => {
        const storage = new MemoryStorage();
        // Shape of IssuedPlayerSession(PlayerIdentity(id, playerName), token, expiresAt) as serialized by Spring.
        const request = vi.fn<typeof fetch>().mockResolvedValueOnce(Response.json({
            player: { id: '7e073419-cb3a-4c2f-855c-07f4ce703b9d', playerName: 'Ari' },
            token: 'backend-token', expiresAt: '2027-01-01T14:43:04.183260Z',
        }, { status: 201 }));
        const sessions = createPlayerSessionApi(request, storage as unknown as Storage);

        vi.stubGlobal('location', { protocol: 'https:', hostname: 'game.example.test' });
        await expect(sessions.signIn!({ username: 'student', password: 'test-password' })).resolves.toEqual({ playerName: 'Ari' });
        expect(storage.getItem('textadventure-player-session-token')).toBe('backend-token');
        expect(request).toHaveBeenCalledWith('/api/sessions/school', expect.objectContaining({
            body: JSON.stringify({ username: 'student', password: 'test-password' }),
        }));
    });

    /*it('does not send credentials to a remote HTTP origin', async () => {
        vi.stubGlobal('location', { protocol: 'http:', hostname: 'game.example.test' });
        const request = vi.fn<typeof fetch>();
        const sessions = createPlayerSessionApi(request, new MemoryStorage() as unknown as Storage);
        await expect(sessions.signIn!({ username: 'student', password: 'test-password' }))
            .rejects.toMatchObject({ code: 'SCHOOL_LOGIN_REQUIRES_HTTPS' });
        expect(request).not.toHaveBeenCalled();
    });*/
    it('rejects a session payload without player.playerName and stores no token', async () => {
        const storage = new MemoryStorage();
        const request = vi.fn<typeof fetch>().mockResolvedValueOnce(Response.json({
            player: { id: 'player-1', name: 'Ari' }, token: 'session-secret', expiresAt: '2026-12-01T12:00:00Z',
        }, { status: 201 }));
        const sessions = createPlayerSessionApi(request, storage as unknown as Storage);

        await expect(sessions.create('Ari')).rejects.toThrow('Unexpected player session response.');
        expect(storage.getItem('textadventure-player-session-token')).toBeNull();
    });
    it('clears an expired session token so the player can start a new session', async () => {
        const storage = new MemoryStorage();
        const request = vi.fn<typeof fetch>()
            .mockResolvedValueOnce(Response.json({
                player: { id: 'player-1', playerName: 'Ari' }, token: 'expired-token', expiresAt: '2026-12-01T12:00:00Z',
            }, { status: 201 }))
            .mockResolvedValueOnce(new Response(null, { status: 401 }));
        const sessions = createPlayerSessionApi(request, storage as unknown as Storage);
        await sessions.create('Ari');
        await expect(sessions.getCurrent()).resolves.toBeNull();
        await expect(sessions.getCurrent()).resolves.toBeNull();
        expect(request).toHaveBeenCalledTimes(2);
    });

    it('preserves the HTTP status and backend error code when session creation fails', async () => {
        const request = vi.fn<typeof fetch>().mockResolvedValue(Response.json({
            code: 'INVALID_PLAYER_NAME', message: 'The name is invalid.',
        }, { status: 400 }));
        const sessions = createPlayerSessionApi(request, new MemoryStorage() as unknown as Storage);

        await expect(sessions.create('Ari')).rejects.toMatchObject({
            name: 'SessionRequestError',
            status: 400,
            code: 'INVALID_PLAYER_NAME',
            details: { endpoint: 'POST /api/sessions', status: 400, code: 'INVALID_PLAYER_NAME' },
        });
    });
});
