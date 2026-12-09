import { useLayoutEffect, useRef, useState } from 'react';
import type { FormEvent, KeyboardEvent } from 'react';
import { maxCommandLength, type GameView } from '../api/types';
import type { GamePhase, HistoryEntry } from '../game/useGame';
import type { PlayerSession } from '../api/session';
import { helpText } from '../content/help.en';
import { uiText } from './uiText';
import HistoryReply from '../game/HistoryReply';
import { RoomContents } from './RoomContents';
import './GameScreen.css';

interface Props {
    view?: GameView;
    entries: HistoryEntry[];
    phase: GamePhase;
    fixtureMode: boolean;
    session?: PlayerSession | null;
    sessionRequired?: boolean;
    connected?: boolean;
    onStartSession?(playerName: string): Promise<boolean>;
    onCommand(text: string): boolean;
    onRetry(): void;
}

const directionOrder = ['north', 'east', 'south', 'west'] as const;
const latestScrollThreshold = 24;

interface CommandRecall {
    index: number;
    draft: string;
}

function LocationEntry({ view }: { view: GameView }) {
    return (
        <div className="ta-location">
            <h2>{view.location.name}</h2>
            <p>{view.location.description}</p>
            <dl>
                {directionOrder.map((direction) => (
                    <div key={direction}>
                        <dt>{uiText.directions[direction]}</dt>
                        <dd>{view.directions?.[direction] ?? uiText.directionUnavailable}</dd>
                    </div>
                ))}
            </dl>
            <RoomContents view={view} />
        </div>
    );
}

export function GameScreen({ view, entries, phase, fixtureMode, session, sessionRequired, connected, onStartSession, onCommand, onRetry }: Props) {
    const [command, setCommand] = useState('');
    const [playerName, setPlayerName] = useState('');
    const [recall, setRecall] = useState<CommandRecall>();
    const [followHistory, setFollowHistory] = useState(true);
    const [composing, setComposing] = useState(false);
    const log = useRef<HTMLDivElement | null>(null);
    const input = useRef<HTMLInputElement | null>(null);
    const buildVersion = import.meta.env.VITE_APP_VERSION?.trim();
    const ready = phase === 'ready';
    const canEdit = ready || phase === 'sending';
    const tooLong = command.length > maxCommandLength;
    const canSubmit = ready && !composing && !tooLong && Boolean(command.trim());
    const commandDescription = [canEdit && 'ta-command-hint', tooLong && 'ta-command-error']
        .filter(Boolean).join(' ') || undefined;

    useLayoutEffect(() => {
        if (followHistory && log.current) log.current.scrollTop = log.current.scrollHeight;
    }, [entries, followHistory]);

    useLayoutEffect(() => {
        const history = log.current;
        if (!followHistory || !history || typeof ResizeObserver === 'undefined') return;

        const observer = new ResizeObserver(() => {
            history.scrollTop = history.scrollHeight;
        });
        observer.observe(history);
        return () => observer.disconnect();
    }, [followHistory]);

    function trackHistoryScroll(history: HTMLDivElement) {
        const distanceToEnd = history.scrollHeight - history.clientHeight - history.scrollTop;
        setFollowHistory(distanceToEnd <= latestScrollThreshold);
    }

    function jumpToLatest() {
        log.current?.focus({ preventScroll: true });
        setFollowHistory(true);
    }

    function retry() {
        input.current?.focus({ preventScroll: true });
        onRetry();
    }

    function updateCommand(text: string) {
        setCommand(text);
        setRecall(undefined);
    }

    function recallCommand(event: KeyboardEvent<HTMLInputElement>) {
        if (!canEdit || composing || event.nativeEvent.isComposing || event.altKey || event.ctrlKey || event.metaKey || event.shiftKey) return;
        if (event.key === 'Escape' && recall) {
            event.preventDefault();
            updateCommand(recall.draft);
            return;
        }
        if (event.key !== 'ArrowUp' && event.key !== 'ArrowDown') return;

        const commands = entries.flatMap((entry) => entry.kind === 'command' ? [entry.text] : []);
        const currentIndex = recall?.index ?? commands.length;
        const nextIndex = currentIndex + (event.key === 'ArrowUp' ? -1 : 1);
        if (nextIndex < 0 || nextIndex > commands.length) return;

        event.preventDefault();
        if (nextIndex === commands.length) {
            updateCommand(recall?.draft ?? '');
        } else {
            setRecall({ index: nextIndex, draft: recall?.draft ?? command });
            setCommand(commands[nextIndex]);
        }
    }

    function submit(event: FormEvent<HTMLFormElement>) {
        event.preventDefault();
        if (canSubmit && onCommand(command)) {
            updateCommand('');
            input.current?.focus();
        }
    }

    return (
        <main className="ta-screen">
            <header className="ta-header">
                <h1>{uiText.title}</h1>
                <div className="ta-meta">
                    {fixtureMode && <span>{uiText.fixtureMode}</span>}
                    {session && <span>{session.playerName}</span>}
                    {session && <span>{connected ? uiText.liveConnected : uiText.liveReconnecting}</span>}
                    {view?.gameTime && <span>{uiText.gameTime(view.gameTime.day, view.gameTime.time)}</span>}
                    <span>{buildVersion ? uiText.appVersion(buildVersion) : uiText.developmentBuild}</span>
                </div>
            </header>

            <div
                className="ta-log"
                ref={log}
                role="log"
                aria-label={uiText.history}
                tabIndex={0}
                onScroll={(event) => trackHistoryScroll(event.currentTarget)}
            >
                {entries.map((entry) => (
                    entry.kind === 'view' ? <LocationEntry key={entry.id} view={entry.view} /> :
                        entry.kind === 'reply' ? <HistoryReply key={entry.id} entry={entry.reply} /> :
                        <p key={entry.id} className={entry.kind === 'command' ? 'ta-entered' : entry.kind === 'event' ? `ta-event ta-event-${entry.eventType}` : undefined}>
                            {entry.kind === 'command' && <span aria-hidden="true">&gt; </span>}
                            {entry.text}
                        </p>
                ))}
            </div>

            <div className="ta-console-status">
                <div className="ta-status" role="status">
                    {phase === 'loading' && uiText.loading}
                    {phase === 'sending' && (
                        <span className="ta-processing">
                            <span className="ta-spinner" aria-hidden="true" />
                            {uiText.sending}
                        </span>
                    )}
                    {phase === 'offline' && uiText.offline}
                </div>
                {!followHistory && (
                    <button className="ta-jump" type="button" onClick={jumpToLatest}>{uiText.jumpToLatest}</button>
                )}
            </div>

            {phase === 'offline' && (
                <div className="ta-offline-actions">
                    <button type="button" onClick={retry}>{uiText.retry}</button>
                    <details className="ta-offline-help">
                        <summary>{uiText.offlineHelp}</summary>
                        <p>{fixtureMode ? helpText.demo : helpText.guide}</p>
                    </details>
                </div>
            )}

            {sessionRequired && onStartSession && phase !== 'offline' && (
                <form className="ta-form" onSubmit={(event) => { event.preventDefault(); void onStartSession(playerName); }}>
                    <label htmlFor="ta-player-name">{uiText.playerName}</label>
                    <div className="ta-command-row">
                        <input id="ta-player-name" value={playerName} onChange={(event) => setPlayerName(event.target.value)} maxLength={40} autoComplete="nickname" />
                        <button disabled={phase === 'loading' || !playerName.trim()} type="submit">{uiText.startGame}</button>
                    </div>
                </form>
            )}

            {!sessionRequired && (
            <form className="ta-form" onSubmit={submit}>
                <div className="ta-command-label">
                    <label htmlFor="ta-command">{uiText.command}</label>
                    {canEdit && <span className="ta-command-hint" id="ta-command-hint">{uiText.commandHint}</span>}
                </div>
                <div className="ta-command-row">
                    <input
                        id="ta-command"
                        ref={input}
                        value={command}
                        onChange={(event) => updateCommand(event.target.value)}
                        onKeyDown={recallCommand}
                        onCompositionStart={() => setComposing(true)}
                        onCompositionEnd={() => setComposing(false)}
                        readOnly={!canEdit}
                        aria-invalid={tooLong || undefined}
                        aria-describedby={commandDescription}
                        placeholder={canEdit ? uiText.placeholder : undefined}
                        autoComplete="off"
                        autoCapitalize="none"
                        enterKeyHint="send"
                    />
                    <button disabled={!canSubmit} type="submit">{uiText.send}</button>
                </div>
                <p className="ta-command-error" id="ta-command-error" aria-live="polite">
                    {tooLong && uiText.tooLong(maxCommandLength)}
                </p>
            </form>
            )}
        </main>
    );
}
