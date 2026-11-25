import { useEffect, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import type { GameView } from '../api/types';
import type { GamePhase, HistoryEntry } from '../game/useGame';
import { uiText } from './uiText';
import { RoomContents } from './RoomContents';
import { HistoryPresentation } from './HistoryPresentation';
import './GameScreen.css';

interface Props {
    view?: GameView;
    entries: HistoryEntry[];
    phase: GamePhase;
    fixtureMode: boolean;
    onCommand(text: string): boolean;
    onRetry(): void;
}

const directionOrder = ['north', 'east', 'south', 'west'] as const;

function LocationEntry({ view }: { view: GameView }) {
    return (
        <div className="ta-location">
            <h2>{view.location.name}</h2>
            <p>{view.location.description}</p>
            <dl>
                {directionOrder.map((direction) => (
                    <div key={direction}>
                        <dt>{uiText.directions[direction]}</dt>
                        <dd>{view.directions[direction]}</dd>
                    </div>
                ))}
            </dl>
            <RoomContents view={view} />
        </div>
    );
}

export function GameScreen({ view, entries, phase, fixtureMode, onCommand, onRetry }: Props) {
    const [command, setCommand] = useState('');
    const log = useRef<HTMLDivElement | null>(null);
    const input = useRef<HTMLInputElement | null>(null);
    const ready = phase === 'ready';

    useEffect(() => {
        if (log.current) log.current.scrollTop = log.current.scrollHeight;
    }, [entries]);

    function submit(event: FormEvent<HTMLFormElement>) {
        event.preventDefault();
        if (onCommand(command)) {
            setCommand('');
            input.current?.focus();
        }
    }

    return (
        <main className="ta-screen">
            <header className="ta-header">
                <h1>{uiText.title}</h1>
                <div className="ta-meta">
                    {fixtureMode && <span>{uiText.fixtureMode}</span>}
                    {view && <span>{uiText.gameTime(view.gameTime.day, view.gameTime.time)}</span>}
                </div>
            </header>

            <div className="ta-log" ref={log} role="log" aria-label={uiText.history} tabIndex={0}>
                {entries.map((entry) => (
                    entry.kind === 'view' ? <LocationEntry key={entry.id} view={entry.view} /> :
                        <div key={entry.id}>
                            <p className={entry.kind === 'command' ? 'ta-entered' : undefined}>
                                {entry.kind === 'command' && <span aria-hidden="true">&gt; </span>}
                                {entry.text}
                            </p>
                            {entry.kind === 'message' && <HistoryPresentation presentation={entry.presentation} />}
                        </div>
                ))}
            </div>

            <div className="ta-status" role="status">
                {phase === 'loading' && uiText.loading}
                {phase === 'sending' && uiText.sending}
                {phase === 'offline' && uiText.offline}
            </div>

            {phase === 'offline' && (
                <button className="ta-retry" type="button" onClick={onRetry}>{uiText.retry}</button>
            )}

            <form className="ta-form" onSubmit={submit}>
                <label htmlFor="ta-command">{uiText.command}</label>
                <div className="ta-command-row">
                    <input
                        id="ta-command"
                        ref={input}
                        value={command}
                        onChange={(event) => setCommand(event.target.value)}
                        readOnly={!ready}
                        placeholder={uiText.placeholder}
                        autoComplete="off"
                    />
                    <button disabled={!ready || !command.trim()} type="submit">{uiText.send}</button>
                </div>
            </form>
        </main>
    );
}
