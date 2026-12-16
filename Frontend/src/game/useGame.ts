import { useCallback, useEffect, useRef, useState } from 'react';
import { GameRequestError } from '../api/client';
import { getGameApi, useLocalFixtures } from '../api/gameApi';
import { SessionRequestError, type PlayerSession, type PlayerSessionApi, type SchoolCredentials } from '../api/session';
import { subscribeToGameEvents } from '../api/events';
import type { GameEvent } from '../api/events';
import { readHelp } from '../api/help';
import { maxCommandLength, type GameView } from '../api/types';
import { uiText } from '../components/uiText';
import { commandHistoryEntry } from './history';
import type { HistoryEntry as Reply } from './history';

type NewEntry = (
    | { kind: 'command' | 'message'; text: string }
    | { kind: 'welcome'; text: string }
    | { kind: 'view'; view: GameView }
    | { kind: 'event'; eventType: 'world' | 'message' | 'system'; text: string }
    | { kind: 'reply'; reply: Reply }
) & { snapshot?: GameView };

export type HistoryEntry = NewEntry & { id: number };
export type GamePhase = 'loading' | 'ready' | 'sending' | 'offline';

function sameRoom(left: GameView, right: GameView): boolean {
    const leftKey = left.location.roomKey?.trim();
    const rightKey = right.location.roomKey?.trim();
    if (leftKey && rightKey) return leftKey === rightKey;
    return left.location.name === right.location.name && left.location.description === right.location.description;
}

function describeVisibleChange(previous: GameView, current: GameView): string | undefined {
    if (!sameRoom(previous, current)) return undefined;

    const departedPlayer = previous.players && current.players
        ? previous.players.find((player) => !current.players?.some((visible) => visible.name === player.name))
        : undefined;
    if (departedPlayer) return `${departedPlayer.name} left the room.`;
    const arrivedPlayer = previous.players && current.players
        ? current.players.find((player) => !previous.players?.some((visible) => visible.name === player.name))
        : undefined;
    if (arrivedPlayer) return `${arrivedPlayer.name} entered the room.`;

    const removedObject = previous.objects && current.objects
        ? previous.objects.find((object) => !current.objects?.some((visible) => visible.name === object.name))
        : undefined;
    if (removedObject) return `${removedObject.name} is no longer here.`;
    const addedObject = previous.objects && current.objects
        ? current.objects.find((object) => !previous.objects?.some((visible) => visible.name === object.name))
        : undefined;
    if (addedObject) return `${addedObject.name} appeared in the room.`;

    const removedNpc = previous.npcs && current.npcs
        ? previous.npcs.find((npc) => !current.npcs?.some((visible) => visible.name === npc.name))
        : undefined;
    if (removedNpc) return `${removedNpc.name} is no longer here.`;
    const addedNpc = previous.npcs && current.npcs
        ? current.npcs.find((npc) => !previous.npcs?.some((visible) => visible.name === npc.name))
        : undefined;
    if (addedNpc) return `${addedNpc.name} appeared in the room.`;
    return undefined;
}

type DiagnosticOperation = 'loadView' | 'restoreSession' | 'startSession' | 'refreshView' | 'sendCommand';

export interface DiagnosticIssue {
    operation: DiagnosticOperation;
    reason: 'failed' | 'timeout' | 'rejected';
    httpStatus?: number;
    code?: string;
    message?: string;
    resolved?: boolean;
}

function requestIssue(operation: DiagnosticOperation, error: unknown): DiagnosticIssue {
    return {
        operation,
        reason: error instanceof DOMException && error.name === 'TimeoutError' ? 'timeout' : 'failed',
        httpStatus: error instanceof GameRequestError || error instanceof SessionRequestError ? error.status : undefined,
        code: error instanceof GameRequestError || error instanceof SessionRequestError
            ? error.code ?? error.name
            : error instanceof Error ? error.name : undefined,
        message: error instanceof Error ? error.message : undefined,
    };
}

const requestRejectionMessages = new Map<string, string>([
    ['INVALID_REQUEST', uiText.invalid],
    ['COMMANDS_UNAVAILABLE', uiText.commandsUnavailable],
    ['UNAVAILABLE', uiText.commandsUnavailable],
    ['PLAYER_NOT_READY', uiText.playerNotReady],
    ['WORLD_UNAVAILABLE', uiText.viewUnavailable],
    ['AUTHENTICATION_REQUIRED', uiText.sessionUnavailable],
    ['ACCESS_DENIED', uiText.commandAccessDenied],
    ['RATE_LIMITED', uiText.commandRateLimited],
]);

export function useGame(
    resolveApi = getGameApi,
    sessionApi?: PlayerSessionApi,
    enableRealtime = true,
) {
    const [view, setView] = useState<GameView>();
    const [entries, setEntries] = useState<HistoryEntry[]>([]);
    const [phase, setPhase] = useState<GamePhase>('loading');
    const [session, setSession] = useState<PlayerSession | null>(null);
    const [sessionRequired, setSessionRequired] = useState(Boolean(sessionApi));
    const [connected, setConnected] = useState(false);
    const [diagnosticIssue, setDiagnosticIssue] = useState<DiagnosticIssue>();
    const activeRequest = useRef<AbortController | null>(null);
    const nextId = useRef(1);
    const [pendingRealtime, setPendingRealtime] = useState<{ revision: number; events: GameEvent[]; session: PlayerSession }>();
    const handledRealtime = useRef(0);

    const append = useCallback((entry: NewEntry) => {
        const item: HistoryEntry = { ...entry, id: nextId.current++ };
        setEntries((previous) => [...previous, item]);
    }, []);

    const showView = useCallback((current: GameView) => {
        setView(current);
        append({ kind: 'view', view: current });
    }, [append]);

    const requestView = useCallback(() => {
        if (activeRequest.current) return;
        const controller = new AbortController();
        activeRequest.current = controller;

        async function fetchView() {
            const api = await resolveApi();
            await sessionApi?.initialize?.(controller.signal);
            controller.signal.throwIfAborted();
            return api.getView(controller.signal);
        }

        return fetchView().then(
            (current) => {
                if (controller.signal.aborted) return;

                showView(current);
                setPhase('ready');
            },
            (error: unknown) => {
                if (controller.signal.aborted) return;

                setDiagnosticIssue(requestIssue('loadView', error));
                setView(undefined);
                if (error instanceof GameRequestError && (error.status === 404 || error.status === 501)) {
                    append({ kind: 'message', text: uiText.viewUnavailable });
                    setPhase('ready');
                } else {
                    setPhase('offline');
                }
            },
        ).finally(() => {
            if (activeRequest.current === controller) activeRequest.current = null;
        });
    }, [append, resolveApi, sessionApi, showView]);

    const loadSession = useCallback(() => {
        if (!sessionApi || activeRequest.current) return;
        const controller = new AbortController();
        activeRequest.current = controller;
        setPhase('loading');
        void sessionApi.getCurrent(controller.signal).then((current) => {
            if (controller.signal.aborted) return;
            setSession(current);
            setSessionRequired(!current);
            if (!current) {
                setView(undefined);
                setPhase('ready');
                return;
            }
            activeRequest.current = null;
            void requestView();
        }).catch((error: unknown) => {
            if (controller.signal.aborted) return;
            setDiagnosticIssue(requestIssue('restoreSession', error));
            setPhase('offline');
        }).finally(() => {
            if (activeRequest.current === controller) activeRequest.current = null;
        });
    }, [requestView, sessionApi]);

    const loadView = useCallback(() => {
        if (activeRequest.current) return;
        if (sessionApi && !session) return loadSession();
        setPhase('loading');
        return requestView();
    }, [loadSession, requestView, sessionApi, session]);

    const startSession = useCallback(async (playerName: string, school?: SchoolCredentials) => {
        const name = playerName.trim();
        if (!sessionApi || (!school && !name) || (school && !sessionApi.signIn) || activeRequest.current) return false;
        const controller = new AbortController();
        activeRequest.current = controller;
        setPhase('loading');
        setDiagnosticIssue(undefined);
        try {
            const created = school && sessionApi.signIn
                ? await sessionApi.signIn(school, name || undefined, controller.signal)
                : await sessionApi.create(name, controller.signal);
            if (controller.signal.aborted) return false;
            setSession(created);
            setSessionRequired(false);
            append({ kind: 'welcome', text: uiText.welcome.help });
            activeRequest.current = null;
            await requestView();
            return true;
        } catch (error) {
            if (!controller.signal.aborted) {
                if (error instanceof SessionRequestError && error.code === 'PLAYER_NAME_REQUIRED') {
                    setPhase('ready');
                    return 'name-required' as const;
                }
                setDiagnosticIssue(requestIssue('startSession', error));
                setPhase('ready');
            }
            return false;
        } finally {
            if (activeRequest.current === controller) activeRequest.current = null;
        }
    }, [append, requestView, sessionApi]);

    useEffect(() => {
        if (!session?.guest || !sessionApi?.logout) return;
        function releaseGuest(event: PageTransitionEvent) {
            if (!event.persisted) void sessionApi?.logout?.();
        }
        window.addEventListener('pagehide', releaseGuest);
        return () => window.removeEventListener('pagehide', releaseGuest);
    }, [session, sessionApi]);

    useEffect(() => {
        if (sessionApi) loadSession();
        else requestView();
        return () => {
            activeRequest.current?.abort();
            activeRequest.current = null;
        };
    }, [loadSession, requestView, sessionApi]);

    useEffect(() => {
        if (!session || !sessionApi || !enableRealtime || useLocalFixtures) return;
        const unsubscribe = subscribeToGameEvents((event) => {
            setPendingRealtime((previous) => ({
                revision: (previous?.revision ?? 0) + 1,
                session,
                events: previous?.session === session
                    ? [...previous.events, event]
                    : [event],
            }));
        }, setConnected);
        return () => { unsubscribe(); setConnected(false); };
    }, [append, enableRealtime, sessionApi, session]);

    const refreshLatest = useCallback((current: GameView) => {
        setView(current);
        // Refresh only the newest output. Older pages own their snapshots.
        setEntries((previous) => {
            const index = previous.findLastIndex((entry) => entry.kind !== 'event');
            if (index < 0) return previous;
            const latest = previous[index];
            const next = [...previous];
            next[index] = latest.kind === 'view'
                ? { ...latest, view: current }
                : { ...latest, snapshot: current };
            return next;
        });
    }, []);

    // Coalesce invalidations and defer refresh until any command has finished. Never replay a command.
    // A phase/session change aborts an older refresh so it cannot overwrite a newer command result.
    useEffect(() => {
        if (!pendingRealtime || pendingRealtime.session !== session || pendingRealtime.revision <= handledRealtime.current || phase !== 'ready' || sessionRequired) return;
        const controller = new AbortController();
        void resolveApi().then((api) => api.getView(controller.signal)).then((current) => {
            if (controller.signal.aborted) return;
            handledRealtime.current = pendingRealtime.revision;
            refreshLatest(current);
            setDiagnosticIssue((issue) => issue?.operation === 'refreshView' ? undefined : issue);
            const events = pendingRealtime.events.filter((item) => item.type === 'state-changed');
            if (!events.length) return;
            const displayed = new Set<string>();
            let needsViewDiff = false;
            for (const event of events) {
                if (displayed.has(event.notificationId)) continue;
                displayed.add(event.notificationId);
                if (event.roomKey && event.roomKey !== current.location.roomKey) continue;
                if (event.message) append({ kind: 'event', eventType: 'message', text: event.message });
                else needsViewDiff = true;
            }
            if (needsViewDiff && view) {
                const message = describeVisibleChange(view, current);
                if (message) append({ kind: 'event', eventType: 'message', text: message });
            }
        }).catch((error: unknown) => {
            if (controller.signal.aborted) return;
            setDiagnosticIssue(requestIssue('refreshView', error));
        });
        return () => controller.abort();
    }, [append, pendingRealtime, phase, refreshLatest, resolveApi, sessionRequired, session, view]);

    useEffect(() => {
        if (!view || phase !== 'ready' || sessionRequired) return;

        const controller = new AbortController();
        let refreshing = false;
        const timer = window.setInterval(async () => {
            if (refreshing || activeRequest.current) return;
            refreshing = true;
            const lastPushRefresh = handledRealtime.current;
            try {
                const api = await resolveApi();
                controller.signal.throwIfAborted();
                const current = await api.getView(controller.signal);
                if (controller.signal.aborted || activeRequest.current || handledRealtime.current !== lastPushRefresh) return;
                setDiagnosticIssue((issue) => issue?.operation === 'refreshView' ? undefined : issue);
                // Scheduled NPC changes can occur between real-time notifications.
                if (sameRoom(view, current) && view.npcs && current.npcs) {
                    const before = new Set(view.npcs.map((npc) => npc.name));
                    const after = new Set(current.npcs.map((npc) => npc.name));
                    const left = [...before].filter((name) => !after.has(name));
                    const arrived = [...after].filter((name) => !before.has(name));
                    if (left.length || arrived.length) {
                        refreshLatest(current);
                        for (const name of left) append({ kind: 'event', eventType: 'message', text: uiText.panels.left(name) });
                        for (const name of arrived) append({ kind: 'event', eventType: 'message', text: uiText.panels.arrived(name) });
                        return;
                    }
                }
                if (current.gameTime) setView({ ...view, gameTime: current.gameTime });
            } catch {
                // Preserve the console and last known time on a failed refresh.
            } finally {
                refreshing = false;
            }
        }, 5000);

        return () => {
            window.clearInterval(timer);
            controller.abort();
        };
    }, [append, phase, refreshLatest, resolveApi, sessionRequired, view]);

    const submit = useCallback((command: string) => {
        if (!command.trim() || phase !== 'ready' || activeRequest.current) return false;
        if (command.length > maxCommandLength) {
            append({ kind: 'message', text: uiText.tooLong(maxCommandLength) });
            return false;
        }

        const controller = new AbortController();
        activeRequest.current = controller;
        setPhase('sending');
        append({ kind: 'command', text: command, snapshot: view });

        async function send() {
            try {
                if (command.trim().toLowerCase() === 'help') {
                    const message = await readHelp(useLocalFixtures, controller.signal);
                    if (controller.signal.aborted) return;
                    append({ kind: 'message', text: message });
                    setPhase('ready');
                    return;
                }

                const normalizedCommand = command.trim().toLowerCase().replace(/[.!?]+$/, '');
                if (normalizedCommand === 'players') {
                    const players = view?.players ?? [];
                    const message = players.length > 0
                        ? `${uiText.playerList.title}\n${players.map((player) => `- ${player.name}`).join('\n')}`
                        : uiText.playerList.empty;
                    append({ kind: 'message', text: message });
                    setPhase('ready');
                    return;
                }

                const api = await resolveApi();
                controller.signal.throwIfAborted();
                const result = await api.sendCommand({ text: command }, controller.signal);
                if (controller.signal.aborted) return;

                const reply = result.status === 'rejected'
                    ? { ...result, message: requestRejectionMessages.get(result.code) ?? result.message }
                    : result;
                if (result.status === 'rejected') {
                    setDiagnosticIssue({
                        operation: 'sendCommand', reason: 'rejected', code: result.code,
                        message: result.message || reply.message,
                    });
                }
                append({ kind: 'reply', reply: commandHistoryEntry(reply), snapshot: result.status === 'ok' ? result.view : view });
                if (result.status === 'ok') {
                    setDiagnosticIssue((issue) => issue?.operation === 'sendCommand' && !issue.resolved
                        ? { ...issue, resolved: true }
                        : issue);
                    if (result.inventory || result.result) setView(result.view);
                    else showView(result.view);
                }
                setPhase('ready');
            } catch (error) {
                if (controller.signal.aborted) return;

                setDiagnosticIssue(requestIssue('sendCommand', error));
                append({ kind: 'message', text: uiText.uncertain });
                activeRequest.current = null;
                void loadView();
            } finally {
                if (activeRequest.current === controller) activeRequest.current = null;
            }
        }

        void send();
        return true;
    }, [append, loadView, phase, resolveApi, showView, view]);

    function logout() {
        if (!sessionApi?.logout) return;
        activeRequest.current?.abort();
        activeRequest.current = null;
        void sessionApi.logout();
        setSession(null);
        setSessionRequired(true);
        setConnected(false);
        setView(undefined);
        setEntries([]);
        setPendingRealtime(undefined);
        handledRealtime.current = 0;
        setDiagnosticIssue(undefined);
        setPhase('ready');
    }

    return { view, entries, phase, submit, loadView, session, sessionRequired, startSession, connected, diagnosticIssue,
        logout: sessionApi?.logout ? logout : undefined };
}
