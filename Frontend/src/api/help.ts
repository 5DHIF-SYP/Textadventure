import { helpText } from '../content/help.en';

function isHelpResponse(value: unknown): value is { message: string } {
    return typeof value === 'object' && value !== null && 'message' in value &&
        typeof value.message === 'string' && value.message.trim().length > 0;
}

export async function readHelp(
    demo: boolean,
    signal: AbortSignal,
    request: typeof fetch = fetch,
): Promise<string> {
    signal.throwIfAborted();
    if (demo) return helpText.demo;

    try {
        const response = await request('/api/help', { headers: { Accept: 'application/json' }, signal });
        if (response.ok) {
            const data: unknown = await response.json();
            signal.throwIfAborted();
            if (isHelpResponse(data)) return `${helpText.guide}\n\n${data.message}`;
        }
    } catch {
        signal.throwIfAborted();
    }

    signal.throwIfAborted();
    return `${helpText.guide}\n\n${helpText.unavailable}`;
}
