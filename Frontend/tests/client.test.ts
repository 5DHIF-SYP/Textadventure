import { afterEach, describe, expect, it, vi } from 'vitest';
import { createHttpGameApi } from '../src/api/client';
import { viewDeadlineMs } from '../src/api/requestDeadline';

afterEach(() => vi.useRealTimers());

const view = {
    location: { name: 'Entrance', description: 'The doors are behind you.' },
    directions: { north: 'A hall.', east: 'A wall.', south: 'A door.', west: 'A window.' },
    gameTime: { day: 1, time: '09:05' },
};

describe('Game HTTP client', () => {
    it('preserves backend status and code for view diagnostics', async () => {
        const warn = vi.spyOn(console, 'warn').mockImplementation(() => undefined);
        const request = vi.fn<typeof fetch>().mockResolvedValue(Response.json({
            status: 'error', code: 'PLAYER_NOT_READY', message: 'Player setup is incomplete.',
        }, { status: 409 }));

        await expect(createHttpGameApi(request).getView()).rejects.toMatchObject({
            name: 'GameRequestError', status: 409, code: 'PLAYER_NOT_READY',
            details: { endpoint: 'GET /api/game/view', status: 409, code: 'PLAYER_NOT_READY' },
        });
        expect(warn).toHaveBeenCalledWith('[Text Adventure API]', {
            endpoint: 'GET /api/game/view', status: 409, code: 'PLAYER_NOT_READY',
        });
    });

    it('accepts a location-only backend view without inventing directions or time (E13-05)', async () => {
        const partial = { location: { name: 'Hall', description: 'Current tile' } };
        const request = vi.fn<typeof fetch>().mockResolvedValue(Response.json(partial));
        await expect(createHttpGameApi(request).getView()).resolves.toEqual(partial);
    });
    it.each([409, 501, 503])('preserves backend boundary error codes and messages for HTTP %i', async (status) => {
        const request = vi.fn<typeof fetch>().mockResolvedValue(Response.json({
            status: 'error', code: 'PLAYER_NOT_READY', message: 'Your player is not initialized.',
        }, { status }));
        await expect(createHttpGameApi(request).sendCommand({ text: 'look' })).resolves.toEqual({
            status: 'rejected', code: 'PLAYER_NOT_READY', message: 'Your player is not initialized.',
        });
    });
    it.each([{ directions: { north: 42 } }, { directions: { hidden: 'Secret' } }, { gameTime: { day: 0, time: '08:00' } }])
    ('rejects malformed optional backend view fields: %o', async (extra) => {
        const request = vi.fn<typeof fetch>().mockResolvedValue(Response.json({ location: view.location, ...extra }));
        await expect(createHttpGameApi(request).getView()).rejects.toThrow();
    });
    it("accepts the player's own map position in the view (E13-03)", async () => {
        const positioned = { location: { ...view.location, position: { x: 25, y: 21, z: 0 } } };
        const request = vi.fn<typeof fetch>().mockResolvedValue(Response.json(positioned));
        await expect(createHttpGameApi(request).getView()).resolves.toEqual(positioned);
    });
    it.each([{ x: 1.5, y: 2, z: 0 }, { x: '1', y: 2, z: 0 }, { x: 1, y: 2 }, 'here', null])
    ('rejects a malformed map position: %o', async (position) => {
        const request = vi.fn<typeof fetch>().mockResolvedValue(Response.json({ location: { ...view.location, position } }));
        await expect(createHttpGameApi(request).getView()).rejects.toThrow();
    });
    it('forwards free text unchanged to the command endpoint (E01-01)', async () => {
        const text = '  Could I walk north, please?  ';
        const signal = new AbortController().signal;
        const result = { status: 'ok', message: 'You step north.', view };
        const request = vi.fn<typeof fetch>().mockResolvedValue(Response.json(result));

        await expect(createHttpGameApi(request).sendCommand({ text }, signal)).resolves.toEqual(result);
        expect(request).toHaveBeenCalledWith('/api/game/commands', {
            method: 'POST',
            headers: { Accept: 'application/json', 'Content-Type': 'application/json' },
            body: JSON.stringify({ text }),
            signal: expect.any(AbortSignal),
        });
    });

    it.each([
        [400, 'INVALID_REQUEST'],
        [501, 'COMMANDS_UNAVAILABLE'],
    ])('normalizes a documented scaffold response with HTTP %i (NFR-10)', async (status, code) => {
        const message = 'The server rejected the command.';
        const request = vi.fn<typeof fetch>().mockResolvedValue(Response.json({ message }, { status }));

        await expect(createHttpGameApi(request).sendCommand({ text: 'north' })).resolves.toEqual({
            status: 'rejected',
            code,
            message,
        });
    });

    it.each([
        [400, 'INVALID_REQUEST'],
        [501, 'COMMANDS_UNAVAILABLE'],
    ])('recognizes HTTP %i without a valid JSON error body (NFR-10)', async (status, code) => {
        const request = vi.fn<typeof fetch>().mockResolvedValue(new Response('<html>Error</html>', { status }));

        await expect(createHttpGameApi(request).sendCommand({ text: 'north' })).resolves.toMatchObject({
            status: 'rejected',
            code,
            message: '',
        });
    });

    it('preserves a structured game rejection (E13-09)', async () => {
        const result = { status: 'rejected', code: 'MOVE_BLOCKED', message: 'The door is closed.' };
        const request = vi.fn<typeof fetch>().mockResolvedValue(Response.json(result));

        await expect(createHttpGameApi(request).sendCommand({ text: 'north' })).resolves.toEqual(result);
    });

    it('preserves the engine inventory fields from a successful response (E05-04)', async () => {
        const inventory = {
            items: [{ key: 'chalk', name: 'Chalk', amount: 2, weightKg: 0.1 }],
            weightKg: 0.2,
            capacityKg: 20,
        };
        const result = { status: 'ok', message: '', view, inventory };
        const request = vi.fn<typeof fetch>().mockResolvedValue(Response.json(result));

        await expect(createHttpGameApi(request).sendCommand({ text: 'inventory' })).resolves.toEqual(result);
    });

    it.each([
        null,
        { items: [{ name: 'Chalk', quantity: 2 }], weightKg: 0.2, capacityKg: 20 },
        { items: [{ key: 'chalk', name: 'Chalk', amount: 0, weightKg: 0.1 }], weightKg: 0, capacityKg: 20 },
        { items: [{ key: 'chalk', name: 'Chalk', amount: 2 }], weightKg: 0.2, capacityKg: 20 },
        { items: [], weightKg: -1, capacityKg: 20 },
        { items: [], weightKg: 0, capacityKg: 0 },
    ])('rejects a malformed engine inventory snapshot (E05-04)', async (inventory) => {
        const request = vi.fn<typeof fetch>().mockResolvedValue(Response.json({
            status: 'ok', message: '', view, inventory,
        }));

        await expect(createHttpGameApi(request).sendCommand({ text: 'inventory' })).rejects.toThrow('Unexpected game response');
    });

    it('rejects the old nested inventory shape (E13-06)', async () => {
        const request = vi.fn<typeof fetch>().mockResolvedValue(Response.json({
            status: 'ok', message: '', view,
            result: { kind: 'inventory', inventory: { items: [], weightKg: 0, capacityKg: 20 } },
        }));

        await expect(createHttpGameApi(request).sendCommand({ text: 'inventory' })).rejects.toThrow('Unexpected game response');
    });

    it('rejects inventory attached to a failed command (E05-02)', async () => {
        const request = vi.fn<typeof fetch>().mockResolvedValue(Response.json({
            status: 'rejected', code: 'TOO_HEAVY', message: 'The item is too heavy.',
            inventory: { items: [], weightKg: 0, capacityKg: 20 },
        }));

        await expect(createHttpGameApi(request).sendCommand({ text: 'take box' })).rejects.toThrow('Unexpected game response');
    });

    it('treats a gateway failure as an unknown result (NFR-10)', async () => {
        const request = vi.fn<typeof fetch>().mockResolvedValue(new Response('Technical details', { status: 502 }));

        await expect(createHttpGameApi(request).sendCommand({ text: 'north' })).rejects.toMatchObject({ status: 502 });
    });

    it('rejects an invalid success response (E13-09)', async () => {
        const result = { status: 'ok', message: 'You step north.', view: { ...view, gameTime: { day: 1, time: '25:00' } } };
        const request = vi.fn<typeof fetch>().mockResolvedValue(Response.json(result));

        await expect(createHttpGameApi(request).sendCommand({ text: 'north' })).rejects.toThrow();
    });

    it('reads the latest server view without caching (E13-09)', async () => {
        const signal = new AbortController().signal;
        const request = vi.fn<typeof fetch>().mockResolvedValue(Response.json(view));

        await expect(createHttpGameApi(request).getView(signal)).resolves.toEqual(view);
        expect(request).toHaveBeenCalledWith('/api/game/view', {
            headers: { Accept: 'application/json' },
            cache: 'no-store',
            signal: expect.any(AbortSignal),
        });
    });

    it('accepts optional visible room content alongside the current view fields (E04-01, E13-05)', async () => {
        const visibleView = {
            ...view,
            objects: [{ name: 'Blackboard', description: 'A large board.', ascii: '[BOARD]' }],
            npcs: [{ name: 'The Teacher' }],
            interactions: ['Look at the Blackboard'],
            players: [{ name: 'Alex' }],
        };
        const request = vi.fn<typeof fetch>().mockResolvedValue(Response.json(visibleView));

        await expect(createHttpGameApi(request).getView()).resolves.toEqual(visibleView);
    });

    it.each([
        { objects: [{ description: 'Missing a name' }] },
        { npcs: [{ name: 'Teacher', ascii: 42 }] },
        { interactions: ['Read', 42] },
        { players: [{ description: 'Missing a name' }] },
    ])('rejects malformed optional room content: %o', async (extra) => {
        const request = vi.fn<typeof fetch>().mockResolvedValue(Response.json({ ...view, ...extra }));

        await expect(createHttpGameApi(request).getView()).rejects.toThrow('Unexpected game response');
    });

    it('aborts a game view with no response by the deadline (E13-01)', async () => {
        vi.useFakeTimers();
        const request = vi.fn<typeof fetch>().mockImplementation((_url, options) => new Promise((_resolve, reject) => {
            const signal = options?.signal;
            signal?.addEventListener('abort', () => reject(signal.reason));
        }));
        const result = expect(createHttpGameApi(request).getView()).rejects.toMatchObject({ name: 'TimeoutError' });

        await vi.advanceTimersByTimeAsync(viewDeadlineMs);

        await result;
        expect(request.mock.calls[0]?.[1]?.signal?.aborted).toBe(true);
        expect(vi.getTimerCount()).toBe(0);
    });

    it('honors caller cancellation before the deadline', async () => {
        vi.useFakeTimers();
        const controller = new AbortController();
        const request = vi.fn<typeof fetch>().mockImplementation((_url, options) => new Promise((_resolve, reject) => {
            const signal = options?.signal;
            signal?.addEventListener('abort', () => reject(signal.reason));
        }));
        const result = expect(createHttpGameApi(request).getView(controller.signal))
            .rejects.toMatchObject({ name: 'AbortError' });

        controller.abort();

        await result;
        expect(vi.getTimerCount()).toBe(0);
    });
});
