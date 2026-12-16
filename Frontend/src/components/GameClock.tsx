import { useEffect, useState } from 'react';
import type { GameView } from '../api/types';
import { advanceGameClock, realMsPerGameMinute } from '../game/gameTime';
import { uiText } from './uiText';

type ClockSnapshot = NonNullable<GameView['gameTime']>;

export function GameClock({ snapshot }: { snapshot: ClockSnapshot }) {
    const [tick, setTick] = useState<{ snapshot: ClockSnapshot; elapsedMs: number }>();

    useEffect(() => {
        const sampledAt = performance.now();
        const timer = window.setInterval(() => {
            setTick({ snapshot, elapsedMs: performance.now() - sampledAt });
        }, Math.ceil(realMsPerGameMinute));
        return () => window.clearInterval(timer);
    }, [snapshot]);

    const clock = tick?.snapshot === snapshot ? advanceGameClock(snapshot, tick.elapsedMs) : snapshot;
    return (
        <span className="ta-game-clock">
            <span className="ta-clock-icon" aria-hidden="true" />
            {uiText.gameTime(clock.day, clock.time)}
        </span>
    );
}
