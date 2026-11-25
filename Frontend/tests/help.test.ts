import { afterEach, describe, expect, it, vi } from 'vitest';
import { readHelp } from '../src/api/help';
import { helpDeadlineMs } from '../src/api/requestDeadline';

afterEach(() => vi.useRealTimers());

describe('help API (E13-11)', () => {
    it('adds the server help to the English playing guide', async () => {
        const request = vi.fn<typeof fetch>().mockResolvedValue(Response.json({ message: 'Server help.' }));
        const { signal } = new AbortController();

        const message = await readHelp(false, signal, request);

        expect(request).toHaveBeenCalledWith('/api/help', expect.objectContaining({ signal: expect.any(AbortSignal) }));
        expect(message).toContain('Use “look”');
        expect(message).toContain('Server help.');
    });

    it('keeps demo help local', async () => {
        const request = vi.fn<typeof fetch>();

        const message = await readHelp(true, new AbortController().signal, request);

        expect(message).toContain('In the demo');
        expect(request).not.toHaveBeenCalled();
    });

    it.each([
        () => Response.json({ message: 42 }),
        () => new Response('Invalid JSON'),
        () => new Response(null, { status: 503 }),
    ])('keeps the guide available when the help response is unusable', async (reply) => {
        const request = vi.fn<typeof fetch>().mockResolvedValue(reply());

        const message = await readHelp(false, new AbortController().signal, request);

        expect(message).toContain('Use “look”');
        expect(message).toContain('Could not load help');
    });

    it('propagates cancellation', async () => {
        const controller = new AbortController();
        const request = vi.fn<typeof fetch>().mockImplementation(() => {
            controller.abort();
            return Promise.reject(controller.signal.reason);
        });

        await expect(readHelp(false, controller.signal, request)).rejects.toMatchObject({ name: 'AbortError' });
    });

    it('shows the local guide when server help takes too long', async () => {
        vi.useFakeTimers();
        const request = vi.fn<typeof fetch>().mockImplementation((_url, options) => new Promise((_resolve, reject) => {
            const signal = options?.signal;
            signal?.addEventListener('abort', () => reject(signal.reason));
        }));
        const result = readHelp(false, new AbortController().signal, request);

        await vi.advanceTimersByTimeAsync(helpDeadlineMs);

        await expect(result).resolves.toContain('Could not load help');
        await expect(result).resolves.toContain('Use “look”');
    });
});
