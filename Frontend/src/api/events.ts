import { getPlayerSessionToken } from './session';
import { logApiFailure, logApiResponse } from './diagnostics';

export interface GameEvent {
    protocolVersion: 1;
    streamId: string;
    sequence: number;
    type: 'resync-required' | 'state-changed';
    notificationId: string;
    emittedAt: string;
    roomKey?: string;
    message?: string;
}

const uuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
const maxFrameCharacters = 65_536;

function isGameEvent(value: unknown): value is GameEvent {
    if (typeof value !== 'object' || value === null || Array.isArray(value)) return false;
    const event = value as Record<string, unknown>;
    return event.protocolVersion === 1 && typeof event.streamId === 'string' && uuid.test(event.streamId) &&
        typeof event.sequence === 'number' && Number.isSafeInteger(event.sequence) && event.sequence >= 1 &&
        (event.type === 'resync-required' || event.type === 'state-changed') &&
        typeof event.notificationId === 'string' && uuid.test(event.notificationId) &&
        typeof event.emittedAt === 'string' && Number.isFinite(Date.parse(event.emittedAt)) &&
        (event.roomKey === undefined || (typeof event.roomKey === 'string' && event.roomKey.length > 0 && event.roomKey.length <= 128)) &&
        (event.message === undefined || (typeof event.message === 'string' && event.message.length > 0 && event.message.length <= 512)) &&
        ((event.roomKey === undefined) === (event.message === undefined));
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

/** Each connection starts a fresh stream. The protocol deliberately has no replay cursor. */
export function subscribeToGameEvents(
    onEvent: (event: GameEvent) => void,
    onStatus: (connected: boolean) => void = () => undefined,
    request: typeof fetch = fetch,
    token: () => string | undefined = getPlayerSessionToken,
): () => void {
    const controller = new AbortController();
    let retryDelay = 1000;

    async function connect() {
        while (!controller.signal.aborted) {
            let reader: ReadableStreamDefaultReader<Uint8Array> | undefined;
            let responseReceived = false;
            const cancel = () => { void reader?.cancel().catch(() => undefined); };
            try {
                const headers = new Headers({ Accept: 'text/event-stream' });
                const currentToken = token();
                if (!currentToken) return;
                headers.set('Authorization', `Bearer ${currentToken}`);
                const response = await request('/api/realtime', { headers, cache: 'no-store', signal: controller.signal });
                responseReceived = true;
                let errorCode: string | undefined;
                if (!response.ok) {
                    const payload: unknown = await response.clone().json().catch(() => undefined);
                    if (typeof payload === 'object' && payload !== null && !Array.isArray(payload) &&
                        typeof (payload as Record<string, unknown>).code === 'string') {
                        errorCode = (payload as Record<string, string>).code;
                    }
                }
                logApiResponse('GET /api/realtime', response.status, errorCode);
                if (response.status === 401 || response.status === 403) return;
                if (!response.ok || !response.body || !response.headers.get('Content-Type')?.startsWith('text/event-stream')) {
                    throw new Error('Event stream unavailable.');
                }
                reader = response.body.getReader();
                controller.signal.addEventListener('abort', cancel, { once: true });
                if (controller.signal.aborted) break;
                onStatus(true);
                const decoder = new TextDecoder();
                let buffer = '';
                let data: string[] = [];
                let streamId: string | undefined;
                let sequence = 0;
                while (!controller.signal.aborted) {
                    const { value, done } = await reader.read();
                    if (done || controller.signal.aborted) break;
                    buffer += decoder.decode(value, { stream: true });
                    if (buffer.length + data.join('\n').length > maxFrameCharacters) throw new Error('Event frame too large.');
                    while (true) {
                        const end = buffer.search(/[\r\n]/);
                        if (end < 0 || (end === buffer.length - 1 && buffer[end] === '\r')) break;
                        const line = buffer.slice(0, end);
                        buffer = buffer.slice(end + (buffer[end] === '\r' && buffer[end + 1] === '\n' ? 2 : 1));
                        if (line === '') {
                            if (data.length) {
                                let event: unknown;
                                try { event = JSON.parse(data.join('\n')); } catch { event = undefined; }
                                if (isGameEvent(event)) {
                                    if ((streamId && event.streamId !== streamId) || event.sequence !== sequence + 1) {
                                        throw new Error('Event ordering changed; resynchronize.');
                                    }
                                    streamId = event.streamId;
                                    sequence = event.sequence;
                                    retryDelay = 1000;
                                    onEvent(event);
                                }
                            }
                            data = [];
                        } else if (line.startsWith('data:')) {
                            data.push(line.slice(5).replace(/^ /, ''));
                        }
                    }
                }
            } catch (error) {
                if (!responseReceived) logApiFailure('GET /api/realtime', error);
                if (controller.signal.aborted) break;
            } finally {
                controller.signal.removeEventListener('abort', cancel);
                await reader?.cancel().catch(() => undefined);
                reader?.releaseLock();
                if (!controller.signal.aborted) onStatus(false);
            }
            if (controller.signal.aborted) break;
            await wait(retryDelay, controller.signal);
            retryDelay = Math.min(retryDelay * 2, 10000);
        }
    }
    void connect();
    return () => controller.abort();
}
