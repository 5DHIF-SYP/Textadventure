// @vitest-environment jsdom

import { act, cleanup, renderHook, waitFor } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { createHttpGameApi, GameRequestError } from '../src/api/client';
import { commandDeadlineMs } from '../src/api/requestDeadline';
import type { GameApi, GameView } from '../src/api/types';
import type { PlayerSessionApi } from '../src/api/session';
import { uiText } from '../src/components/uiText';
import { useGame } from '../src/game/useGame';

const entrance: GameView = {
    location: { name: 'Entrance', description: 'The doors are behind you.' },
    directions: { north: 'A hall.', east: 'A wall.', south: 'A door.', west: 'A window.' },
    gameTime: { day: 1, time: '09:05' },
};
const hallway: GameView = {
    ...entrance,
    location: { name: 'Hallway', description: 'Classrooms line the hall.' },
};

function setup() {
    const api = {
        getView: vi.fn<GameApi['getView']>().mockResolvedValue(entrance),
        sendCommand: vi.fn<GameApi['sendCommand']>().mockResolvedValue({
            status: 'ok',
            message: 'You step north.',
            view: hallway,
        }),
    };
    const resolveApi = async () => api;
    return { api, resolveApi };
}

afterEach(() => {
    cleanup();
    vi.useRealTimers();
});

describe('game console', () => {
    it('enrolls a restored session before loading the view and retries safely (E02-06, E10-07)', async () => {
        const { api, resolveApi } = setup();
        const initialize = vi.fn().mockRejectedValueOnce(new Error('World unavailable')).mockResolvedValue(undefined);
        const sessions: PlayerSessionApi = { getCurrent: async () => ({ playerName: 'Ari' }), create: vi.fn(), initialize };
        const { result } = renderHook(() => useGame(resolveApi, sessions, false));
        await waitFor(() => expect(result.current.phase).toBe('offline'));
        expect(api.getView).not.toHaveBeenCalled();
        await act(async () => { await result.current.loadView(); });
        await waitFor(() => expect(result.current.phase).toBe('ready'));
        expect(initialize).toHaveBeenCalledTimes(2);
        expect(api.getView).toHaveBeenCalledTimes(1);
    });
    it('requires a session before loading the view, then starts a named player session (E10-05)', async () => {
        const { api, resolveApi } = setup();
        const sessions: PlayerSessionApi = {
            getCurrent: vi.fn().mockResolvedValue(null),
            create: vi.fn(async (playerName) => ({ playerName })),
        };
        const { result } = renderHook(() => useGame(resolveApi, sessions, false));
        await waitFor(() => expect(result.current.sessionRequired).toBe(true));
        expect(api.getView).not.toHaveBeenCalled();

        await act(async () => {
            await expect(result.current.startSession('  Ari  ')).resolves.toBe(true);
        });

        expect(sessions.create).toHaveBeenCalledExactlyOnceWith('Ari', expect.any(AbortSignal));
        expect(result.current.session).toEqual({ playerName: 'Ari' });
        expect(result.current.sessionRequired).toBe(false);
        expect(result.current.view).toEqual(entrance);
    });

    it('restores the existing session and its current view after reload (E10-07)', async () => {
        const { api, resolveApi } = setup();
        const sessions: PlayerSessionApi = {
            getCurrent: vi.fn().mockResolvedValue({ playerName: 'Ari' }),
            create: vi.fn(),
        };
        const { result } = renderHook(() => useGame(resolveApi, sessions, false));
        await waitFor(() => expect(result.current.view).toEqual(entrance));

        expect(result.current.session).toEqual({ playerName: 'Ari' });
        expect(result.current.sessionRequired).toBe(false);
        expect(api.getView).toHaveBeenCalledExactlyOnceWith(expect.any(AbortSignal));
    });

    it('shows server-confirmed movement and discards a duplicate in-flight submission (E13-01)', async () => {
        const { api, resolveApi } = setup();
        const { result } = renderHook(() => useGame(resolveApi), { reactStrictMode: true });
        await waitFor(() => expect(result.current.phase).toBe('ready'));

        const text = '  Could I walk north? ';
        act(() => {
            expect(result.current.submit(text)).toBe(true);
            expect(result.current.submit(text)).toBe(false);
        });

        await waitFor(() => expect(result.current.phase).toBe('ready'));
        expect(api.sendCommand).toHaveBeenCalledExactlyOnceWith({ text }, expect.any(AbortSignal));
        expect(result.current.view).toEqual(hallway);
        expect(result.current.entries).toMatchObject([
            { kind: 'view', view: entrance },
            { kind: 'command', text },
            { kind: 'reply', reply: { message: 'You step north.' } },
            { kind: 'view', view: hallway },
        ]);
    });

    it('lists players in the current location without sending the command to the backend', async () => {
        const { api, resolveApi } = setup();
        api.getView.mockResolvedValue({ ...entrance, players: [{ name: 'Alex' }, { name: 'Mina' }] });
        const { result } = renderHook(() => useGame(resolveApi, undefined, false));
        await waitFor(() => expect(result.current.phase).toBe('ready'));

        act(() => { expect(result.current.submit(' Players? ')).toBe(true); });
        await waitFor(() => expect(result.current.phase).toBe('ready'));

        expect(api.sendCommand).not.toHaveBeenCalled();
        expect(result.current.entries.at(-1)).toMatchObject({
            kind: 'message', text: `${uiText.playerList.title}\n- Alex\n- Mina`,
        });
    });

    it('reports an empty player list without contacting the backend', async () => {
        const { api, resolveApi } = setup();
        const { result } = renderHook(() => useGame(resolveApi, undefined, false));
        await waitFor(() => expect(result.current.phase).toBe('ready'));

        act(() => { expect(result.current.submit('players')).toBe(true); });
        await waitFor(() => expect(result.current.phase).toBe('ready'));

        expect(api.sendCommand).not.toHaveBeenCalled();
        expect(result.current.entries.at(-1)).toMatchObject({ kind: 'message', text: uiText.playerList.empty });
    });

    it.each([404, 501])('allows commands without a server view when it returns %i (E13-01)', async (status) => {
        const { api, resolveApi } = setup();
        api.getView.mockRejectedValue(new GameRequestError(status));
        api.sendCommand.mockResolvedValue({
            status: 'rejected',
            code: 'COMMANDS_UNAVAILABLE',
            message: 'Commands cannot be executed yet. The game engine is not connected.',
        });
        const { result } = renderHook(() => useGame(resolveApi));
        await waitFor(() => expect(result.current.phase).toBe('ready'));
        expect(result.current.view).toBeUndefined();
        expect(result.current.entries).toMatchObject([{ kind: 'message', text: uiText.viewUnavailable }]);

        act(() => { expect(result.current.submit('look')).toBe(true); });
        await waitFor(() => expect(result.current.phase).toBe('ready'));
        expect(result.current.entries.at(-1)).toMatchObject({
            kind: 'reply', reply: { message: uiText.commandsUnavailable, rejected: true },
        });
        expect(api.getView).toHaveBeenCalledTimes(1);
    });

    it('keeps commands blocked when the server denies access to the view (E13-09)', async () => {
        const { api, resolveApi } = setup();
        api.getView.mockRejectedValueOnce(new GameRequestError(403));
        const { result } = renderHook(() => useGame(resolveApi));
        await waitFor(() => expect(result.current.phase).toBe('offline'));

        act(() => { expect(result.current.submit('look')).toBe(false); });
        expect(api.sendCommand).not.toHaveBeenCalled();
        await act(async () => { await result.current.loadView(); });
        expect(result.current.phase).toBe('ready');
        expect(result.current.view).toEqual(entrance);
    });

    it('checks blank and oversized input against the command API limit (NFR-06)', async () => {
        const { api, resolveApi } = setup();
        const { result } = renderHook(() => useGame(resolveApi));
        await waitFor(() => expect(result.current.phase).toBe('ready'));

        const maxLengthCommand = '💬'.repeat(500);
        act(() => {
            expect(result.current.submit(' \t  ')).toBe(false);
            expect(result.current.submit(maxLengthCommand + 'a')).toBe(false);
        });
        expect(api.sendCommand).not.toHaveBeenCalled();
        expect(result.current.entries.at(-1)).toMatchObject({ kind: 'message', text: uiText.tooLong(1000) });

        act(() => { expect(result.current.submit(maxLengthCommand)).toBe(true); });
        await waitFor(() => expect(result.current.phase).toBe('ready'));
        expect(api.sendCommand).toHaveBeenCalledExactlyOnceWith({ text: maxLengthCommand }, expect.any(AbortSignal));
    });

    it('keeps the last known view on a rejected command and explains invalid input (NFR-10)', async () => {
        const { api, resolveApi } = setup();
        api.sendCommand.mockResolvedValue({
            status: 'rejected',
            code: 'INVALID_REQUEST',
            message: "Please send a command as JSON with a non-blank 'text' string.",
        });
        const { result } = renderHook(() => useGame(resolveApi));
        await waitFor(() => expect(result.current.phase).toBe('ready'));

        act(() => { expect(result.current.submit('look')).toBe(true); });
        await waitFor(() => expect(result.current.phase).toBe('ready'));
        expect(result.current.entries.at(-1)).toMatchObject({
            kind: 'reply', reply: { message: uiText.invalid, rejected: true },
        });
        expect(result.current.view).toEqual(entrance);
        expect(api.getView).toHaveBeenCalledTimes(1);
    });

    it.each([
        [401, uiText.sessionUnavailable],
        [403, uiText.commandAccessDenied],
        [429, uiText.commandRateLimited],
    ])('explains a command rejected with HTTP %i without refreshing the view (NFR-10)', async (status, message) => {
        const request = vi.fn<typeof fetch>()
            .mockResolvedValueOnce(Response.json(entrance))
            .mockResolvedValueOnce(new Response('<html>Request rejected</html>', { status }));
        const api = createHttpGameApi(request);
        const resolveApi = async () => api;
        const { result } = renderHook(() => useGame(resolveApi));
        await waitFor(() => expect(result.current.phase).toBe('ready'));

        act(() => { expect(result.current.submit('look')).toBe(true); });
        await waitFor(() => expect(result.current.phase).toBe('ready'));

        expect(result.current.entries.at(-1)).toMatchObject({ kind: 'reply', reply: { message, rejected: true } });
        expect(result.current.view).toEqual(entrance);
        expect(request.mock.calls.map(([url]) => url)).toEqual(['/api/game/view', '/api/game/commands']);
    });

    it('reads the latest view after a lost response without replaying the command (E13-09)', async () => {
        const { api, resolveApi } = setup();
        api.getView.mockResolvedValueOnce(entrance).mockResolvedValueOnce(hallway);
        api.sendCommand.mockRejectedValue(new Error('Connection lost'));
        const { result } = renderHook(() => useGame(resolveApi));
        await waitFor(() => expect(result.current.phase).toBe('ready'));

        act(() => { expect(result.current.submit('north')).toBe(true); });
        await waitFor(() => expect(result.current.view).toEqual(hallway));
        expect(result.current.entries.at(-2)).toMatchObject({ kind: 'message', text: uiText.uncertain });
        expect(api.sendCommand).toHaveBeenCalledTimes(1);
        expect(api.getView).toHaveBeenCalledTimes(2);
    });

    it('ends command processing on timeout and reads the view without sending the command again (E13-12)', async () => {
        vi.useFakeTimers();
        const request = vi.fn<typeof fetch>()
            .mockResolvedValueOnce(Response.json(entrance))
            .mockImplementationOnce((_url, options) => new Promise((_resolve, reject) => {
                const signal = options?.signal;
                signal?.addEventListener('abort', () => reject(signal.reason));
            }))
            .mockResolvedValueOnce(Response.json(hallway));
        const api = createHttpGameApi(request);
        const resolveApi = async () => api;
        const { result } = renderHook(() => useGame(resolveApi));
        await act(async () => { await vi.advanceTimersByTimeAsync(0); });

        act(() => { expect(result.current.submit('north')).toBe(true); });
        expect(result.current.phase).toBe('sending');
        await act(async () => { await vi.advanceTimersByTimeAsync(commandDeadlineMs); });

        expect(result.current.phase).toBe('ready');
        expect(result.current.view).toEqual(hallway);
        expect(result.current.entries.at(-2)).toMatchObject({ kind: 'message', text: uiText.uncertain });
        expect(request.mock.calls.map(([url]) => url)).toEqual(['/api/game/view', '/api/game/commands', '/api/game/view']);
    });

    it('aborts an in-flight command when the console unmounts (E13-01)', async () => {
        const { api, resolveApi } = setup();
        api.sendCommand.mockImplementation((_command, signal) => new Promise((_resolve, reject) => {
            signal?.addEventListener('abort', () => reject(signal.reason));
        }));
        const { result, unmount } = renderHook(() => useGame(resolveApi));
        await waitFor(() => expect(result.current.phase).toBe('ready'));

        act(() => { expect(result.current.submit('north')).toBe(true); });
        await waitFor(() => expect(api.sendCommand).toHaveBeenCalledTimes(1));
        const signal = api.sendCommand.mock.calls[0]?.[1];
        unmount();

        expect(signal?.aborted).toBe(true);
        expect(api.getView).toHaveBeenCalledTimes(1);
    });
});
