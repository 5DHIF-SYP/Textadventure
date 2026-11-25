import type { CommandPresentation } from '../api/types';

interface Props {
    presentation?: CommandPresentation;
}

export function HistoryPresentation({ presentation }: Props) {
    if (!presentation) return null;
    if (presentation.type === 'text' || presentation.type === 'ai') {
        return <p className={presentation.type === 'ai' ? 'ta-ai-response' : undefined}>{presentation.text}</p>;
    }
    if (presentation.type === 'object') {
        return <section className="ta-object-presentation">
            <h3>{presentation.object.name}</h3>
            {presentation.object.description && <p>{presentation.object.description}</p>}
            {presentation.object.ascii && <pre>{presentation.object.ascii}</pre>}
        </section>;
    }
    return null;
}
