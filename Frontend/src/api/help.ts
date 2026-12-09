import { helpText } from '../content/help.en';

export async function readHelp(
    demo: boolean,
    signal: AbortSignal,
): Promise<string> {
    signal.throwIfAborted();
    return demo ? helpText.demo : helpText.guide;
}
