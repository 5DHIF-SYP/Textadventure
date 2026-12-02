import { afterEach, describe, expect, it, vi } from 'vitest';
import { subscribeToGameEvents } from '../src/api/events';

const streamId = '12345678-1234-1234-1234-123456789abc';
const notice = (sequence: number, type = 'state-changed') => ({
    protocolVersion: 1, streamId, sequence, type,
    notificationId: '87654321-1234-1234-1234-123456789abc', emittedAt: '2026-12-02T12:00:00Z',
});
const response = (stream: ReadableStream<Uint8Array>) => new Response(stream, { headers: { 'Content-Type': 'text/event-stream' } });
const bytes = (value: string) => new TextEncoder().encode(value);
afterEach(() => vi.useRealTimers());

describe('authorized backend invalidations (E10-02, E10-07, E13-08)', () => {
    it('parses chunked CRLF frames, ignores heartbeats/malformed messages and cancels the reader', async () => {
        const cancelled = vi.fn();
        const first = notice(1, 'resync-required');
        const second = notice(2);
        const source = new ReadableStream<Uint8Array>({
            start(controller) {
                controller.enqueue(bytes(': heartbeat\r\ndata: {broken}\r\n\r\ndata: ' + JSON.stringify(first) + '\r'));
                controller.enqueue(bytes('\n\r\ndata: ' + JSON.stringify(second) + '\r\n\r\n'));
            }, cancel: cancelled,
        });
        const request = vi.fn<typeof fetch>().mockResolvedValue(response(source));
        const events: unknown[] = [];
        let received!: () => void;
        const done = new Promise<void>((resolve) => { received = resolve; });
        const stop = subscribeToGameEvents((event) => {
            events.push(event);
            if (events.length === 2) received();
        }, undefined, request, () => 'secret');
        await done;
        stop();
        await vi.waitFor(() => expect(cancelled).toHaveBeenCalled());
        expect(events).toEqual([first, second]);
        expect(request.mock.calls[0]?.[0]).toBe('/api/realtime');
        const headers = new Headers(request.mock.calls[0]?.[1]?.headers);
        expect(headers.get('Authorization')).toBe('Bearer secret');
        expect(headers.get('Accept')).toBe('text/event-stream');
        expect(headers.has('Last-Event-ID')).toBe(false);
    });

    it('reconnects with a fresh token and sequence after EOF and never sends a replay cursor', async () => {
        vi.useFakeTimers();
        const stream = (close: boolean) => new ReadableStream<Uint8Array>({ start(controller) {
            controller.enqueue(bytes('data: ' + JSON.stringify(notice(1, 'resync-required')) + '\n\n'));
            if (close) controller.close();
        } });
        const request = vi.fn<typeof fetch>().mockResolvedValueOnce(response(stream(true))).mockResolvedValueOnce(response(stream(false)));
        const token = vi.fn().mockReturnValueOnce('first-token').mockReturnValue('new-token');
        const events = vi.fn();
        const stop = subscribeToGameEvents(events, undefined, request, token);
        await vi.advanceTimersByTimeAsync(1100);
        expect(events).toHaveBeenCalledTimes(2);
        expect(new Headers(request.mock.calls[1]?.[1]?.headers).get('Authorization')).toBe('Bearer new-token');
        expect(new Headers(request.mock.calls[1]?.[1]?.headers).has('Last-Event-ID')).toBe(false);
        stop();
    });

    it('rejects oversized frames and stops retrying after credentials are rejected', async () => {
        vi.useFakeTimers();
        const cancel = vi.fn();
        const stream = new ReadableStream<Uint8Array>({ start(controller) { controller.enqueue(bytes('data: ' + 'x'.repeat(70_000))); }, cancel });
        const request = vi.fn<typeof fetch>().mockResolvedValueOnce(response(stream)).mockResolvedValue(new Response(null, { status: 401 }));
        const events = vi.fn();
        const stop = subscribeToGameEvents(events, undefined, request, () => 'token');
        await vi.advanceTimersByTimeAsync(20_000);
        expect(request).toHaveBeenCalledTimes(2);
        expect(events).not.toHaveBeenCalled();
        expect(cancel).toHaveBeenCalled();
        stop();
    });
});