import { useCallback, useEffect, useRef, useState } from 'react';
import { GameRequestError } from '../api/client';
import { getGameApi, useLocalFixtures } from '../api/gameApi';
import { readHelp } from '../api/help';
import type { GameView } from '../api/types';
import { uiText } from '../components/uiText';

export type HistoryEntry =
    | { id: number; kind: 'command' | 'message'; text: string }
    | { id: number; kind: 'view'; view: GameView };

type NewEntry =
    | { kind: 'command' | 'message'; text: string }
    | { kind: 'view'; view: GameView };
export type GamePhase = 'loading' | 'ready' | 'sending' | 'offline';

export function useGame() {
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

    const loadView = useCallback(async () => {
        if (activeRequest.current) return;
        const controller = new AbortController();
        activeRequest.current = controller;
        setPhase('loading');

        try {
            const api = await getGameApi();
            const current = await api.getView(controller.signal);
            if (controller.signal.aborted) return;

            showView(current);
            setPhase('ready');
        } catch {
            if (!controller.signal.aborted) setPhase('offline');
        } finally {
            if (activeRequest.current === controller) activeRequest.current = null;
        }
    }, [showView]);

    useEffect(() => {
        void loadView();
        return () => {
            activeRequest.current?.abort();
            activeRequest.current = null;
        };
    }, [loadView]);

    const submit = useCallback((text: string) => {
        const command = text.trim();
        if (!command || phase !== 'ready' || activeRequest.current) return false;

        const controller = new AbortController();
        activeRequest.current = controller;
        setPhase('sending');
        append({ kind: 'command', text: command });

        async function send() {
            try {
                if (command.toLowerCase() === 'help') {
                    const message = await readHelp(useLocalFixtures, controller.signal);
                    if (controller.signal.aborted) return;
                    append({ kind: 'message', text: message });
                    setPhase('ready');
                    return;
                }

                const api = await getGameApi();
                const result = await api.sendCommand({ text: command }, controller.signal);
                if (controller.signal.aborted) return;

                append({ kind: 'message', text: result.message });
                if (result.status === 'ok') showView(result.view);
                setPhase('ready');
            } catch (error) {
                if (controller.signal.aborted) return;

                if (error instanceof GameRequestError && error.status === 400) {
                    append({ kind: 'message', text: error.message || uiText.invalid });
                    setPhase('ready');
                } else {
                    append({ kind: 'message', text: uiText.uncertain });
                    activeRequest.current = null;
                    void loadView();
                }
            } finally {
                if (activeRequest.current === controller) activeRequest.current = null;
            }
        }

        void send();
        return true;
    }, [append, loadView, phase, showView]);

    return { view, entries, phase, submit, loadView };
}
