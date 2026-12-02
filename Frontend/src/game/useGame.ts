import { useCallback, useEffect, useRef, useState } from 'react';
import { GameRequestError } from '../api/client';
import { getGameApi, useLocalFixtures } from '../api/gameApi';
import { SessionRequestError, type PlayerSession, type PlayerSessionApi } from '../api/session';
import { subscribeToGameEvents } from '../api/events';
import { readHelp } from '../api/help';
import { maxCommandLength, type GameView } from '../api/types';
import { uiText } from '../components/uiText';
import { commandHistoryEntry } from './history';
import type { HistoryEntry as Reply } from './history';

type NewEntry =
    | { kind: 'command' | 'message'; text: string }
    | { kind: 'view'; view: GameView }
    | { kind: 'event'; eventType: 'world' | 'message' | 'system'; text: string }
    | { kind: 'reply'; reply: Reply };

export type HistoryEntry = NewEntry & { id: number };
export type GamePhase = 'loading' | 'ready' | 'sending' | 'offline';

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
    const [pendingRealtime, setPendingRealtime] = useState<{ revision: number; changed: boolean; session: PlayerSession }>();
    const handledRealtime = useRef(0);
    const hasView = Boolean(view);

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

    const startSession = useCallback(async (playerName: string) => {
        const name = playerName.trim();
        if (!sessionApi || !name || activeRequest.current) return false;
        const controller = new AbortController();
        activeRequest.current = controller;
        setPhase('loading');
        try {
            const created = await sessionApi.create(name, controller.signal);
            if (controller.signal.aborted) return false;
            setSession(created);
            setSessionRequired(false);
            activeRequest.current = null;
            await requestView();
            return true;
        } catch (error) {
            if (!controller.signal.aborted) {
                setDiagnosticIssue(requestIssue('startSession', error));
                setPhase('offline');
            }
            return false;
        } finally {
            if (activeRequest.current === controller) activeRequest.current = null;
        }
    }, [requestView, sessionApi]);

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
                changed: event.type === 'state-changed' || Boolean(previous?.session === session && previous.changed && previous.revision > handledRealtime.current),
            }));
        }, setConnected);
        return () => { unsubscribe(); setConnected(false); };
    }, [append, enableRealtime, sessionApi, session]);

    // Coalesce invalidations and defer refresh until any command has finished. Never replay a command.
    // A phase/session change aborts an older refresh so it cannot overwrite a newer command result.
    useEffect(() => {
        if (!pendingRealtime || pendingRealtime.session !== session || pendingRealtime.revision <= handledRealtime.current || phase !== 'ready' || sessionRequired) return;
        const controller = new AbortController();
        void resolveApi().then((api) => api.getView(controller.signal)).then((current) => {
            if (controller.signal.aborted) return;
            handledRealtime.current = pendingRealtime.revision;
            setView(current);
            if (pendingRealtime.changed) {
                append({ kind: 'event', eventType: 'world', text: uiText.worldUpdated });
                append({ kind: 'view', view: current });
            }
        }).catch((error: unknown) => {
            if (controller.signal.aborted) return;
            setDiagnosticIssue(requestIssue('refreshView', error));
            setPhase('offline');
        });
        return () => controller.abort();
    }, [append, pendingRealtime, phase, resolveApi, sessionRequired, session]);

    useEffect(() => {
        if (!hasView || phase !== 'ready' || sessionRequired) return;

        const controller = new AbortController();
        let refreshing = false;
        const timer = window.setInterval(async () => {
            if (refreshing || activeRequest.current) return;
            refreshing = true;
            try {
                const api = await resolveApi();
                controller.signal.throwIfAborted();
                const { gameTime } = await api.getView(controller.signal);
                if (!controller.signal.aborted && !activeRequest.current && gameTime) {
                    setView((current) => current && { ...current, gameTime });
                }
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
    }, [hasView, phase, resolveApi, sessionRequired]);

    const submit = useCallback((command: string) => {
        if (!command.trim() || phase !== 'ready' || activeRequest.current) return false;
        if (command.length > maxCommandLength) {
            append({ kind: 'message', text: uiText.tooLong(maxCommandLength) });
            return false;
        }

        const controller = new AbortController();
        activeRequest.current = controller;
        setPhase('sending');
        append({ kind: 'command', text: command });

        async function send() {
            try {
                if (command.trim().toLowerCase() === 'help') {
                    const message = await readHelp(useLocalFixtures, controller.signal);
                    if (controller.signal.aborted) return;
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
                append({ kind: 'reply', reply: commandHistoryEntry(reply) });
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
    }, [append, loadView, phase, resolveApi, showView]);

    return { view, entries, phase, submit, loadView, session, sessionRequired, startSession, connected, diagnosticIssue };
}
