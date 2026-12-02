import { getPlayerSessionToken } from './session';
import type { GameView } from './types';

export type GameEvent =
    | { type: 'world' | 'message' | 'system'; message: string; view?: GameView }
    | { kind: 'quest-update'; quest: { title: string; objectives: string[] }; view?: GameView };

function isRecord(value: unknown): value is Record<string, unknown> {
    return typeof value === 'object' && value !== null && !Array.isArray(value);
}

function isGameView(value: unknown): value is GameView {
    if (!isRecord(value) || !isRecord(value.location) || !isRecord(value.directions) || !isRecord(value.gameTime)) return false;
    const directions = value.directions;
    const gameTime = value.gameTime;
    return typeof value.location.name === 'string' && typeof value.location.description === 'string' &&
        ['north', 'east', 'south', 'west'].every((direction) => typeof directions[direction] === 'string') &&
        typeof gameTime.day === 'number' && Number.isInteger(gameTime.day) &&
        typeof gameTime.time === 'string' && /^(?:[01][0-9]|2[0-3]):[0-5][0-9]$/.test(gameTime.time);
}

function isGameEvent(value: unknown): value is GameEvent {
    if (!isRecord(value) || (value.view !== undefined && !isGameView(value.view))) return false;
    if (value.kind === 'quest-update') {
        return isRecord(value.quest) && typeof value.quest.title === 'string' &&
            Array.isArray(value.quest.objectives) && value.quest.objectives.every((item) => typeof item === 'string');
    }
    return ['world', 'message', 'system'].includes(String(value.type)) && typeof value.message === 'string';
}

function wait(ms: number, signal: AbortSignal): Promise<void> {
    return new Promise((resolve) => {
        const finish = () => {
            clearTimeout(timer);
            signal.removeEventListener('abort', finish);
            resolve();
        };
        const timer = setTimeout(finish, ms);
        signal.addEventListener('abort', finish, { once: true });
        if (signal.aborted) finish();
    });
}

export function subscribeToGameEvents(
    onEvent: (event: GameEvent) => void,
    onStatus: (connected: boolean) => void = () => undefined,
    request: typeof fetch = fetch,
    token: () => string | undefined = getPlayerSessionToken,
): () => void {
    const controller = new AbortController();
    let lastEventId = '';
    let retryDelay = 1000;

    async function connect() {
        while (!controller.signal.aborted) {
            try {
                const headers = new Headers({ Accept: 'text/event-stream' });
                const currentToken = token();
                if (currentToken) headers.set('Authorization', `Bearer ${currentToken}`);
                if (lastEventId) headers.set('Last-Event-ID', lastEventId);
                const response = await request('/api/events', {
                    headers, cache: 'no-store', signal: controller.signal,
                });
                if (!response.ok || !response.body) throw new Error('Event stream unavailable.');

                onStatus(true);
                retryDelay = 1000;
                const reader = response.body.getReader();
                const decoder = new TextDecoder();
                let buffer = '';
                let data: string[] = [];

                while (!controller.signal.aborted) {
                    const { value, done } = await reader.read();
                    if (done) break;
                    buffer += decoder.decode(value, { stream: true });
                    const lines = buffer.split(/\r?\n/);
                    buffer = lines.pop() ?? '';
                    for (const line of lines) {
                        if (line === '') {
                            if (data.length) {
                                try {
                                    const event: unknown = JSON.parse(data.join('\n'));
                                    if (isGameEvent(event)) onEvent(event);
                                } catch { /* Ignore malformed payloads and keep the stream alive. */ }
                            }
                            data = [];
                        } else if (line.startsWith('data:')) {
                            data.push(line.slice(5).trimStart());
                        } else if (line.startsWith('id:')) {
                            lastEventId = line.slice(3).trimStart();
                        }
                    }
                }
                await reader.cancel();
            } catch {
                if (controller.signal.aborted) break;
            }
            onStatus(false);
            await wait(retryDelay, controller.signal);
            retryDelay = Math.min(retryDelay * 2, 10000);
        }
        onStatus(false);
    }

    void connect();
    return () => controller.abort();
}
