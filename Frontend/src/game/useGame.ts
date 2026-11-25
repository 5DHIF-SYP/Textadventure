import { useCallback, useEffect, useRef, useState } from 'react';
import { GameRequestError } from '../api/client';
import { getGameApi, useLocalFixtures } from '../api/gameApi';
import { readHelp } from '../api/help';
import { maxCommandLength, type GameView } from '../api/types';
import { uiText } from '../components/uiText';
import { commandHistoryEntry } from './history';
import type { HistoryEntry as Reply } from './history';

type NewEntry =
    | { kind: 'command' | 'message'; text: string }
    | { kind: 'view'; view: GameView }
    | { kind: 'reply'; reply: Reply };

export type HistoryEntry = NewEntry & { id: number };
export type GamePhase = 'loading' | 'ready' | 'sending' | 'offline';

const requestRejectionMessages = new Map<string, string>([
    ['INVALID_REQUEST', uiText.invalid],
    ['COMMANDS_UNAVAILABLE', uiText.commandsUnavailable],
    ['AUTHENTICATION_REQUIRED', uiText.sessionUnavailable],
    ['ACCESS_DENIED', uiText.commandAccessDenied],
    ['RATE_LIMITED', uiText.commandRateLimited],
]);

export function useGame(resolveApi = getGameApi) {
    const [view, setView] = useState<GameView>();
    const [entries, setEntries] = useState<HistoryEntry[]>([]);
    const [phase, setPhase] = useState<GamePhase>('loading');
    const activeRequest = useRef<AbortController | null>(null);
    const nextId = useRef(1);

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
    }, [append, resolveApi, showView]);

    const loadView = useCallback(() => {
        if (activeRequest.current) return;

        setPhase('loading');
        return requestView();
    }, [requestView]);

    useEffect(() => {
        void requestView();
        return () => {
            activeRequest.current?.abort();
            activeRequest.current = null;
        };
    }, [requestView]);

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
                append({ kind: 'reply', reply: commandHistoryEntry(reply) });
                if (result.status === 'ok') {
                    if (result.inventory || result.result) setView(result.view);
                    else showView(result.view);
                }
                setPhase('ready');
            } catch {
                if (controller.signal.aborted) return;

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

    return { view, entries, phase, submit, loadView };
}
