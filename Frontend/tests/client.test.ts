import { describe, expect, it, vi } from 'vitest';
import { createHttpGameApi } from '../src/api/client';

const view = {
    location: { name: 'Entrance', description: 'The doors are behind you.' },
    directions: { north: 'A hall.', east: 'A wall.', south: 'A door.', west: 'A window.' },
    gameTime: { day: 1, time: '09:05' },
};

describe('Game HTTP client', () => {
    it('forwards free text unchanged to the command endpoint (E01-01)', async () => {
        const text = '  Could I walk north, please?  ';
        const signal = new AbortController().signal;
        const result = { status: 'ok', message: 'You step north.', view };
        const request = vi.fn<typeof fetch>().mockResolvedValue(Response.json(result));

        await expect(createHttpGameApi(request).sendCommand({ text }, signal)).resolves.toEqual(result);
        expect(request).toHaveBeenCalledWith('/api/commands', {
            method: 'POST',
            headers: { Accept: 'application/json', 'Content-Type': 'application/json' },
            body: JSON.stringify({ text }),
            signal,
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

    it('preserves a structured game rejection (E13-09)', async () => {
        const result = { status: 'rejected', code: 'MOVE_BLOCKED', message: 'The door is closed.' };
        const request = vi.fn<typeof fetch>().mockResolvedValue(Response.json(result));

        await expect(createHttpGameApi(request).sendCommand({ text: 'north' })).resolves.toEqual(result);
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
            signal,
        });
    });
});
