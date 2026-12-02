import { helpText } from '../content/help.en';
import { helpDeadlineMs, withinRequestDeadline } from './requestDeadline';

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
        const message = await withinRequestDeadline(signal, helpDeadlineMs, async (requestSignal) => {
            const response = await request('/api/help', {
                headers: { Accept: 'application/json' },
                signal: requestSignal,
            });
            if (!response.ok) return undefined;

            const data: unknown = await response.json();
            if (isHelpResponse(data)) return data.message;
        });
        if (message) return `${helpText.guide}\n\n${message}`;
    } catch {
        signal.throwIfAborted();
    }

    signal.throwIfAborted();
    return `${helpText.guide}\n\n${helpText.unavailable}`;
}
