export const viewDeadlineMs = 10_000;
export const helpDeadlineMs = 10_000;
export const commandDeadlineMs = 30_000;

export async function withinRequestDeadline<T>(
    callerSignal: AbortSignal | undefined,
    milliseconds: number,
    run: (signal: AbortSignal) => Promise<T>,
): Promise<T> {
    callerSignal?.throwIfAborted();
    const deadline = new AbortController();
    const signal = callerSignal ? AbortSignal.any([callerSignal, deadline.signal]) : deadline.signal;
    const timer = setTimeout(() => {
        deadline.abort(new DOMException('The game server took too long to respond.', 'TimeoutError'));
    }, milliseconds);

    try {
        const result = await run(signal);
        signal.throwIfAborted();
        return result;
    } finally {
        clearTimeout(timer);
    }
}
