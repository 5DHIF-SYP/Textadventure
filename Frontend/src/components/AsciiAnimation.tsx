import { useEffect, useState } from 'react';
import { asciiAnimations } from './asciiAnimations';

export function AsciiAnimation({ name }: { name: string }) {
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
