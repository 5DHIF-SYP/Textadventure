import { describe, expect, it, vi } from 'vitest';
import { subscribeToGameEvents } from '../src/api/events';

describe('authorized live events (E10-02, E13-07, E13-08)', () => {
    it('parses messages and quest updates on an authenticated SSE stream', async () => {
        const stream = new ReadableStream<Uint8Array>({
            start(controller) {
                controller.enqueue(new TextEncoder().encode([
                    'id: event-1\n',
                    'data: {"type":"message","message":"A player arrived."}\n\n',
                    'id: event-2\n',
                    'data: {"kind":"quest-update","quest":{"title":"Find chalk","objectives":["Check the office"]}}\n\n',
                ].join('')));
            },
        });
        const request = vi.fn<typeof fetch>().mockResolvedValue(new Response(stream, {
            headers: { 'Content-Type': 'text/event-stream' },
        }));
        const events: unknown[] = [];
        let resolveReceived!: () => void;
        const received = new Promise<void>((resolve) => { resolveReceived = resolve; });
        const stop = subscribeToGameEvents((event) => {
            events.push(event);
            if (events.length === 2) resolveReceived();
        }, undefined, request, () => 'session-token');

        await received;
        stop();

        expect(events).toEqual([
            { type: 'message', message: 'A player arrived.' },
            { kind: 'quest-update', quest: { title: 'Find chalk', objectives: ['Check the office'] } },
        ]);
        expect(request.mock.calls[0]?.[0]).toBe('/api/events');
        const headers = new Headers(request.mock.calls[0]?.[1]?.headers);
        expect(headers.get('Accept')).toBe('text/event-stream');
        expect(headers.get('Authorization')).toBe('Bearer session-token');
    });
});
