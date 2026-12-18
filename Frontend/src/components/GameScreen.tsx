import { useEffect, useLayoutEffect, useRef, useState } from 'react';
import type { FormEvent, KeyboardEvent } from 'react';
import { maxCommandLength, type DebugLocation, type GameView, type MapPosition } from '../api/types';
import { viewDeadlineMs, withinRequestDeadline } from '../api/requestDeadline';
import type { DiagnosticIssue, GamePhase, HistoryEntry } from '../game/useGame';
import type { PlayerSession } from '../api/session';
import { helpText } from '../content/help.en';
import { asciiMapFloorLabels, asciiMapFloors, floorForLevel, parseMapCommand, playerMarker, splitAtPlayer, type MapFloor } from '../content/map.en';
import { uiText } from './uiText';
import HistoryReply from '../game/HistoryReply';
import { buildTerminalPages } from '../game/terminalPages';
import { RoomContents } from './RoomContents';
import { DebugWindow } from './DebugWindow';
import { AdminPanel } from './AdminPanel';
import { GameClock } from './GameClock';
import { SessionForm, type StartSession } from './SessionForm';
import './GameScreen.css';
import { RoomPanels } from './RoomPanels';

// History IDs increase across commands and events. Only queue new notifications.
function ActivityPopup({ entries }: { entries: HistoryEntry[] }) {
    const [seen, setSeen] = useState(() => entries.findLast((entry) => entry.kind !== 'event')?.id ?? -1);
    const current = entries.find((entry) => entry.id > seen && entry.kind === 'event');
    const id = current?.id;
    useEffect(() => {
        if (id === undefined) return;
        const timer = window.setTimeout(() => setSeen(id), 4000);
        return () => window.clearTimeout(timer);
    }, [id]);

    return (
        <div className="ta-activity" aria-live="polite" aria-atomic="true" aria-label={uiText.panels.activity}>
            {current?.kind === 'event' && <div key={id}>{current.text}</div>}
        </div>
    );
}

function PlayerName({ name }: { name: string }) {
    const slot = useRef<HTMLSpanElement>(null);
    const text = useRef<HTMLSpanElement>(null);

    useLayoutEffect(() => {
        const container = slot.current;
        const label = text.current;
        if (!container || !label) return;
        function fit() {
            if (!container || !label) return;
            // Layout widths ignore transforms, so resizing can restore the original size.
            const available = container.clientWidth;
            const natural = label.offsetWidth;
            label.style.transform = available > 0 && natural > available
                ? `scale(${available / natural})` : 'none';
        }
        fit();
        if (typeof ResizeObserver === 'undefined') return;
        const observer = new ResizeObserver(fit);
        observer.observe(container);
        observer.observe(label);
        return () => observer.disconnect();
    }, [name]);

    return (
        <span className="ta-player-name" ref={slot} title={name}>
            <span ref={text}>{name}</span>
        </span>
    );
}

interface Props {
    view?: GameView;
    entries: HistoryEntry[];
    phase: GamePhase;
    fixtureMode: boolean;
    session?: PlayerSession | null;
    sessionRequired?: boolean;
    connected?: boolean;
    diagnosticIssue?: DiagnosticIssue;
    schoolSignIn?: boolean;
    onStartSession?: StartSession;
    onLogout?(): void;
    onCommand(text: string): boolean;
    onLoadDebugLocation?(signal: AbortSignal): Promise<DebugLocation>;
    onRetry(): void;
}

const directionOrder = ['north', 'east', 'south', 'west'] as const;

interface CommandRecall {
    index: number;
    draft: string;
}

const mainHallFloorsByKey = new Map<string, MapFloor>([['main-hall', 'eg'], ['og-main-hall', 'og']]);
const mainHallFloorsByName = new Map<string, MapFloor>([['main hall', 'eg'], ['main hall og', 'og']]);

function MapDiagram({ floor, fixtureMode, position }: { floor: MapFloor; fixtureMode: boolean; position?: MapPosition }) {
    const [content, setContent] = useState<string>(asciiMapFloors[floor]);
    const diagram = useRef<HTMLPreElement>(null);
    const marker = useRef<HTMLSpanElement>(null);
    const positionFloor = position && floorForLevel(position.z);
    const onThisFloor = position !== undefined && positionFloor === floor;
    const split = onThisFloor ? splitAtPlayer(content, position.x, position.y) : undefined;
    const markerShown = split !== undefined;
    // Keep the marker in view when the player moves, without scrolling the page itself.
    useLayoutEffect(() => {
        const pre = diagram.current;
        const span = marker.current;
        if (!markerShown || !pre || !span) return;
        pre.scrollLeft = Math.max(0, span.offsetLeft - pre.clientWidth / 2);
        pre.scrollTop = Math.max(0, span.offsetTop - pre.clientHeight / 2);
    }, [markerShown, position?.x, position?.y, floor]);
    useEffect(() => {
        if (fixtureMode) return;
        const controller = new AbortController();
        let timer: number | undefined;
        async function refresh() {
            try {
                const payload: unknown = await withinRequestDeadline(controller.signal, viewDeadlineMs, async (signal) => {
                    const response = await fetch(`/api/game/map?floor=${floor}`, { cache: 'no-store', signal });
                    if (!response.ok) throw new Error('Map unavailable');
                    return response.json();
                });
                if (typeof payload === 'object' && payload !== null &&
                    'floor' in payload && payload.floor === floor &&
                    'content' in payload && typeof payload.content === 'string' && payload.content.trim()) {
                    setContent(payload.content);
                }
            } catch {
                // Keep the last valid diagram, or the bundled copy if the server is offline.
            }
            if (!controller.signal.aborted) timer = window.setTimeout(refresh, 2000);
        }
        void refresh();
        return () => {
            controller.abort();
            window.clearTimeout(timer);
        };
    }, [floor, fixtureMode]);
    return (
        <>
            {positionFloor !== undefined && !onThisFloor && <p className="ta-map-notice">{uiText.mapPlayerOtherFloor}</p>}
            {position !== undefined && (positionFloor === undefined || (onThisFloor && !markerShown)) &&
                <p className="ta-map-notice">{uiText.mapPlayerUnknown}</p>}
            <pre ref={diagram} aria-label={asciiMapFloorLabels[floor]}>
                {split ? (
                    <>
                        {split.before}
                        <span ref={marker} className="ta-map-player" role="img" aria-label={uiText.mapPlayerMarker}
                            title={uiText.mapPlayerMarker}>{playerMarker}</span>
                        {split.after}
                    </>
                ) : content}
            </pre>
        </>
    );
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

export function GameScreen({ view, entries, phase, fixtureMode, session, sessionRequired, connected, diagnosticIssue, schoolSignIn = false, onStartSession, onLogout, onCommand, onRetry, onLoadDebugLocation }: Props) {
    const [command, setCommand] = useState('');
    const [recall, setRecall] = useState<CommandRecall>();
    const [selectedPage, setSelectedPage] = useState<{ id: number; entryCount: number } | null>(null);
    const [composing, setComposing] = useState(false);
    const [debugOpen, setDebugOpen] = useState(false);
    const [localCommandPage, setLocalCommandPage] = useState<number>();
    const [mapNotice, setMapNotice] = useState<string>();
    // A floor the player chose with "map eg"/"map og"; undefined follows the player's own floor.
    const [chosenFloor, setChosenFloor] = useState<{ floor: MapFloor; followedFloor?: MapFloor }>();
    const position = view?.location.position;
    const currentRoomKey = view?.location.roomKey?.trim();
    const currentRoom = currentRoomKey || view?.location.name.trim().toLowerCase();
    // Each floor has a Main Hall; views without coordinates fall back to that hall's floor.
    const mainHallFloor = currentRoomKey ? mainHallFloorsByKey.get(currentRoomKey) : mainHallFloorsByName.get(currentRoom ?? '');
    const playerFloor = floorForLevel(position?.z) ?? mainHallFloor;
    // Changing floors (e.g. via the stairs) drops a manual choice so the map follows the player again.
    const activeChoice = chosenFloor && chosenFloor.followedFloor === playerFloor ? chosenFloor.floor : undefined;
    const mapFloor: MapFloor = activeChoice ?? playerFloor ?? 'eg';
    const mapOpen = Boolean(view) && !sessionRequired;
    useEffect(() => {
        function toggleDebug(event: globalThis.KeyboardEvent) {
            if (event.repeat || event.isComposing || !event.altKey || !event.shiftKey ||
                event.ctrlKey || event.metaKey || event.code !== 'KeyD') return;
            event.preventDefault();
            setDebugOpen((open) => !open);
        }
        window.addEventListener('keydown', toggleDebug);
        return () => window.removeEventListener('keydown', toggleDebug);
    }, []);
    const input = useRef<HTMLInputElement | null>(null);
    const logoutDialog = useRef<HTMLDialogElement>(null);
    const cancelLogout = useRef<HTMLButtonElement>(null);
    const output = entries.filter((entry) => entry.kind !== 'event');
    const pages = buildTerminalPages(output);
    const selectedIndex = selectedPage?.entryCount === output.length
        ? pages.findIndex((page) => page.id === selectedPage.id)
        : -1;
    const currentPageIndex = selectedIndex >= 0 ? selectedIndex : pages.length - 1;
    const currentPage = pages[currentPageIndex];
    const pageEntries = currentPage?.entries ?? [];
    const pageHasView = pageEntries.some((entry) => entry.kind === 'view');
    const pageStartsWithCommand = pageEntries[0]?.kind === 'command';
    const showWelcome = !sessionRequired &&
        pageEntries.some((entry) => entry.kind === 'welcome');
    const showRoom = !session?.guest || !showWelcome;
    const latest = currentPageIndex === pages.length - 1;
    const saved = pageEntries.findLast((entry) => entry.kind === 'view' || entry.snapshot);
    const snapshot = saved?.kind === 'view' ? saved.view : saved?.snapshot;
    const pageView = latest ? view ?? snapshot : snapshot;
    const pageCommand = pageEntries[0]?.kind === 'command'
        ? pageEntries[0].text.trim().toLowerCase().replace(/[.!?]+$/, '') : '';
    // Map and debug are handled locally and don't create command pages.
    const showPanels = !sessionRequired && pageView &&
        (showRoom || currentPage?.id === localCommandPage);
    const appendCurrentView = showRoom && pageView && !pageHasView && pageStartsWithCommand;

    const buildVersion = import.meta.env.VITE_APP_VERSION?.trim();
    const ready = phase === 'ready';
    const canEdit = ready || phase === 'sending';
    const tooLong = command.length > maxCommandLength;
    const canSubmit = ready && !composing && !tooLong && Boolean(command.trim());
    const commandDescription = [canEdit && 'ta-command-hint', tooLong && 'ta-command-error']
        .filter(Boolean).join(' ') || undefined;

    function selectPage(index: number) {
        if (index >= pages.length - 1) {
            setSelectedPage(null);
            return;
        }
        const page = pages[index];
        if (page) setSelectedPage({ id: page.id, entryCount: output.length });
    }

    function navigatePages(event: KeyboardEvent<HTMLElement>) {
        if (composing || event.nativeEvent.isComposing || event.altKey || event.ctrlKey || event.metaKey || event.shiftKey) return;
        const target = event.target;
        if (target instanceof HTMLElement && (target.isContentEditable || target.matches('input, textarea, select'))) return;

        const key = event.key.toLowerCase();
        const direction = key === 'arrowleft' || key === 'a' ? -1 : key === 'arrowright' || key === 'b' ? 1 : 0;
        const nextIndex = currentPageIndex + direction;
        if (!direction || nextIndex < 0 || nextIndex >= pages.length) return;

        event.preventDefault();
        selectPage(nextIndex);
    }

    function retry() {
        input.current?.focus({ preventScroll: true });
        onRetry();
    }

    function updateCommand(text: string) {
        setCommand(text);
        setRecall(undefined);
        setMapNotice(undefined);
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

    function finishSession() {
        onLogout?.();
        updateCommand('');
        setSelectedPage(null);
        setLocalCommandPage(undefined);
        setChosenFloor(undefined);
        setMapNotice(undefined);
    }

    function submit(event: FormEvent<HTMLFormElement>) {
        event.preventDefault();
        const mapCommand = parseMapCommand(command);
        if (canEdit && !composing && !tooLong && mapCommand) {
            setLocalCommandPage(currentPage?.id);
            updateCommand('');
            if (mapCommand.action === 'hide') {
                setMapNotice(uiText.mapAlwaysVisible);
            } else {
                setChosenFloor(mapCommand.floor && { floor: mapCommand.floor, followedFloor: playerFloor });
                setMapNotice(undefined);
            }
            input.current?.focus();
            return;
        }
        if (canEdit && !composing && command.trim().toLowerCase() === 'debug') {
            setLocalCommandPage(currentPage?.id);
            setDebugOpen((open) => !open);
            updateCommand('');
            return;
        }
        if (canSubmit && onCommand(command)) {
            updateCommand('');
            input.current?.focus();
        }
    }

    return (
        <div className={['ta-workspace', (mapOpen || debugOpen) && 'ta-workspace-side-panel',
            showPanels && 'ta-with-panels'].filter(Boolean).join(' ')}>
            {showPanels && <RoomPanels key={pageView.location.roomKey ?? pageView.location.name} view={pageView} />}
            <main className="ta-screen" onKeyDown={navigatePages}>
                <header className="ta-header">
                    <h1>{uiText.title}</h1>
                    <div className="ta-meta">
                        <span className="ta-build">{buildVersion ? uiText.appVersion(buildVersion) : uiText.developmentBuild}</span>
                    </div>
                    {(view?.gameTime || session || fixtureMode) && (
                        <div className="ta-statusbar">
                            <div className="ta-game-meta">
                                {view?.gameTime && <GameClock snapshot={view.gameTime} />}
                                {fixtureMode ? <span>{uiText.fixtureMode}</span> : session && (
                                    <span className="ta-live-indicator" data-connected={connected || undefined}>
                                    {connected ? uiText.liveConnected : uiText.liveReconnecting}
                                </span>
                                )}
                            </div>
                            {session && (
                                <div className="ta-profile">
                                <span className="ta-player">
                                    <span className="ta-user-icon" aria-hidden="true" />
                                    <PlayerName name={session.playerName} />
                                </span>
                                    {onLogout && (
                                        <button className="ta-logout" type="button" onClick={() => {
                                            logoutDialog.current?.showModal();
                                            cancelLogout.current?.focus();
                                        }}>{uiText.logout}</button>
                                    )}
                                </div>
                            )}
                        </div>
                    )}
                    {session?.admin && onLogout && !fixtureMode && (
                        <AdminPanel onReload={onRetry} onReset={finishSession} />
                    )}
                </header>

                {session && onLogout && (
                    <dialog ref={logoutDialog} className="ta-logout-dialog"
                            aria-labelledby="ta-logout-title" aria-describedby="ta-logout-message">
                        <h2 id="ta-logout-title">{uiText.logoutConfirmation.title}</h2>
                        <p id="ta-logout-message">{uiText.logoutConfirmation.message}</p>
                        <div className="ta-dialog-actions">
                            <button ref={cancelLogout} type="button" onClick={() => logoutDialog.current?.close()}>
                                {uiText.logoutConfirmation.cancel}
                            </button>
                            <button type="button" onClick={() => {
                                logoutDialog.current?.close();
                                finishSession();
                            }}>{uiText.logout}</button>
                        </div>
                    </dialog>
                )}

                <div className="ta-terminal">
                    <div
                        className="ta-log"
                        role="log"
                        aria-label={uiText.history}
                        aria-keyshortcuts="ArrowLeft ArrowRight A B"
                        tabIndex={0}
                        onClick={sessionRequired ? undefined : (event) => event.currentTarget.focus()}
                    >
                        {sessionRequired && (
                            <section className="ta-welcome ta-login" aria-labelledby="ta-login-title">
                                <p className="ta-login-eyebrow">{uiText.login.eyebrow}</p>
                                <h2 id="ta-login-title">{uiText.login.title}</h2>
                                <p>{schoolSignIn ? uiText.welcome.start : uiText.login.intro}</p>
                                {onStartSession && (
                                    <SessionForm schoolSignIn={schoolSignIn} busy={phase === 'loading'} start={onStartSession}
                                                 error={diagnosticIssue?.operation === 'startSession' ? diagnosticIssue.code ?? 'UNKNOWN' : undefined} />
                                )}
                            </section>
                        )}
                        {showWelcome && (
                            <section className="ta-welcome" aria-labelledby="ta-welcome-title">
                                <h2 id="ta-welcome-title">{uiText.welcome.title}</h2>
                                <p>{uiText.welcome.intro}</p>
                                <p>{uiText.welcome.instructions}</p>
                                <h3>{uiText.welcome.examplesTitle}</h3>
                                <ul>
                                    {uiText.welcome.examples.map(({ command, description }) => (
                                        <li key={command}><code>{command}</code> — {description}</li>
                                    ))}
                                </ul>
                            </section>
                        )}
                        {pageEntries.map((entry) => (
                            entry.kind === 'welcome' ||
                            (entry.kind === 'message' && pageCommand === 'players' &&
                                (entry.text === uiText.playerList.empty || entry.text.startsWith(uiText.playerList.title))) ? null :
                                entry.kind === 'view' ? (showRoom && <LocationEntry key={entry.id} view={entry.view} />) :
                                    entry.kind === 'reply' ? <HistoryReply key={entry.id} entry={pageCommand !== 'look' || entry.reply.rejected || !pageView?.objects || !pageView.npcs ? entry.reply : {
                                        ...entry.reply,
                                        message: entry.reply.message.replace(/(?:^|\s+)You can see:[^\r\n]*/i, '').trim(),
                                    }} /> :
                                        <p key={entry.id} className={entry.kind === 'command' ? 'ta-entered' : undefined}>
                                            {entry.kind === 'command' && <span aria-hidden="true">&gt; </span>}
                                            {entry.text}
                                        </p>
                        ))}
                        {appendCurrentView && currentPage && <LocationEntry key={`current-view-${currentPage.id}`} view={pageView} />}
                    </div>
                    {!sessionRequired && <ActivityPopup entries={entries} />}
                </div>

                {currentPage && (
                    <>
                        <nav className="ta-pagination" aria-label={uiText.historyPages}>
                            <button type="button" disabled={currentPageIndex <= 0} onClick={() => selectPage(currentPageIndex - 1)}>
                                {uiText.previousPage}
                            </button>
                            <span>{uiText.pageCounter(currentPageIndex + 1, pages.length)}</span>
                            <button type="button" disabled={currentPageIndex >= pages.length - 1} onClick={() => selectPage(currentPageIndex + 1)}>
                                {uiText.nextPage}
                            </button>
                        </nav>
                        <p className="ta-page-keyboard-hint">{uiText.pageKeyboardHint}</p>
                    </>
                )}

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

                {!sessionRequired && (
                    <form className="ta-form" onSubmit={submit}>
                        <div className="ta-command-label">
                            <label htmlFor="ta-command">{uiText.command}</label>
                            {canEdit && <span className="ta-command-hint" id="ta-command-hint">{uiText.commandHint}</span>}
                        </div>
                        <div className="ta-command-row ta-command-row-game">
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
                        {mapNotice && <p className="ta-map-notice" role="status">{mapNotice}</p>}
                        <p className="ta-debug-hint">{uiText.debug.hint}</p>
                    </form>
                )}
            </main>
            {(mapOpen || debugOpen) && (
                <div className="ta-side-panel">
                    {mapOpen && (
                        <section id="ta-map-panel" className="ta-map-panel" aria-label={uiText.mapPanelTitle}>
                            <h2>{uiText.mapPanelTitle}</h2>
                            <p className="ta-map-floor-label">{uiText.mapFloors[mapFloor]}</p>
                            <p className="ta-map-legend">{uiText.mapPlayerLegend(playerMarker)}</p>
                            <MapDiagram key={mapFloor} floor={mapFloor} fixtureMode={fixtureMode} position={position} />
                        </section>
                    )}
                    {debugOpen && (
                        <DebugWindow
                            phase={phase}
                            fixtureMode={fixtureMode}
                            sessionActive={Boolean(session)}
                            connected={Boolean(connected)}
                            entryCount={entries.length}
                            location={view?.location.name}
                            issue={diagnosticIssue}
                            loadLocation={fixtureMode ? undefined : onLoadDebugLocation}
                        />
                    )}
                </div>
            )}
        </div>
    );
}
