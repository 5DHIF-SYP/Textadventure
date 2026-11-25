import { useEffect, useState } from 'react';
import type { CommandPresentation } from '../api/types';
import { asciiAnimations } from './asciiAnimations';

interface Props {
    presentation?: CommandPresentation;
}

function AnimationPresentation({ name }: { name: string }) {
    const animation = asciiAnimations[name];
    const [currentFrame, setCurrentFrame] = useState({ name, index: 0 });
    const frame = currentFrame.name === name ? currentFrame.index : 0;

    useEffect(() => {
        if (!animation || animation.frames.length < 2) return;
        const timer = window.setInterval(() => {
            setCurrentFrame((previous) => ({
                name,
                index: (previous.name === name ? previous.index + 1 : 1) % animation.frames.length,
            }));
        }, animation.intervalMs);
        return () => window.clearInterval(timer);
    }, [animation, name]);

    return <pre className="ta-animation" aria-label={`${name} animation`}>
        {animation?.frames[frame] ?? `[${name}]`}
    </pre>;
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
    if (presentation.type === 'animation') return <AnimationPresentation name={presentation.animation} />;
    return null;
}
