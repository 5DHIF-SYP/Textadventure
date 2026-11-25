import type { CommandPresentation } from '../api/types';

interface Props {
    presentation?: CommandPresentation;
}

export function HistoryPresentation({ presentation }: Props) {
    if (!presentation) return null;
    if (presentation.type === 'text' || presentation.type === 'ai') {
        return <p className={presentation.type === 'ai' ? 'ta-ai-response' : undefined}>{presentation.text}</p>;
    }
    return null;
}
