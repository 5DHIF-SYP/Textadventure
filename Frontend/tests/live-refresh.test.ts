// @vitest-environment jsdom
import { act, cleanup, renderHook, waitFor } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { subscribeToGameEvents } from '../src/api/events';
import type { GameEvent } from '../src/api/events';
import type { GameApi, GameView } from '../src/api/types';
import type { PlayerSessionApi } from '../src/api/session';
import { useGame } from '../src/game/useGame';
import views from '../src/mocks/views.json';

vi.mock('../src/api/events', () => ({ subscribeToGameEvents: vi.fn() }));
afterEach(() => { cleanup(); vi.clearAllMocks(); vi.useRealTimers(); });
const event: GameEvent = { protocolVersion: 1, streamId: '12345678-1234-1234-1234-123456789abc', sequence: 1,
    type: 'state-changed', notificationId: '87654321-1234-1234-1234-123456789abc', emittedAt: '2026-12-02T12:00:00Z',
    roomKey: 'main-hall', message: 'probe2 picked up the Chalk' };

const hall = { ...views.start, location: { ...views.start.location, roomKey: 'main-hall' } };
const updatedHall = { ...hall, objects: [] };

it('defers/coalesces invalidations during a command, refreshes the authorized view and never resends commands', async () => {
    let receive!: (event: GameEvent) => void;
    vi.mocked(subscribeToGameEvents).mockImplementation((callback) => { receive = callback; return () => undefined; });
    let finish!: (value: Awaited<ReturnType<GameApi['sendCommand']>>) => void;
    const api: GameApi = { getView: vi.fn().mockResolvedValueOnce(hall).mockResolvedValue(updatedHall),
        sendCommand: vi.fn().mockImplementation(() => new Promise((resolve) => { finish = resolve; })) };
    const sessions: PlayerSessionApi = { getCurrent: async () => ({ playerName: 'Ari' }), create: vi.fn() };
    const resolveApi = async () => api;
    const { result } = renderHook(() => useGame(resolveApi, sessions, true));
    await waitFor(() => expect(result.current.phase).toBe('ready'));
    act(() => { result.current.submit('look'); });
    await waitFor(() => expect(api.sendCommand).toHaveBeenCalledTimes(1));
    act(() => { receive(event); receive({ ...event, sequence: 2 }); });
    expect(api.getView).toHaveBeenCalledTimes(1);
    await act(async () => { finish({ status: 'ok', message: 'Looked.', view: views.start }); });
    await waitFor(() => expect(result.current.view).toEqual(updatedHall));
    expect(api.getView).toHaveBeenCalledTimes(2);
    expect(api.sendCommand).toHaveBeenCalledTimes(1);
    expect(result.current.entries.filter((entry) => entry.kind === 'event')).toMatchObject([
        { text: 'probe2 picked up the Chalk' },
    ]);
    expect(result.current.entries.filter((entry) => entry.kind === 'view')).toHaveLength(2);
});

it('refreshes the current room silently when a change belongs to another room', async () => {
    let receive!: (event: GameEvent) => void;
    vi.mocked(subscribeToGameEvents).mockImplementation((callback) => { receive = callback; return () => undefined; });
    const api: GameApi = { getView: vi.fn().mockResolvedValueOnce(hall).mockResolvedValue(updatedHall), sendCommand: vi.fn() };
    const sessions: PlayerSessionApi = { getCurrent: async () => ({ playerName: 'Ari' }), create: vi.fn() };
    const { result } = renderHook(() => useGame(async () => api, sessions, true));
    await waitFor(() => expect(result.current.phase).toBe('ready'));

    act(() => receive({ ...event, roomKey: 'remote-classroom' }));

    await waitFor(() => expect(result.current.view).toEqual(updatedHall));
    expect(result.current.entries.some((entry) => entry.kind === 'event')).toBe(false);
});

it('does not add an extra room view after the player own command', async () => {
    let receive!: (event: GameEvent) => void;
    vi.mocked(subscribeToGameEvents).mockImplementation((callback) => { receive = callback; return () => undefined; });
    const api: GameApi = {
        getView: vi.fn().mockResolvedValue(hall),
        sendCommand: vi.fn().mockResolvedValue({ status: 'ok', message: 'Looked.', view: hall }),
    };
    const sessions: PlayerSessionApi = { getCurrent: async () => ({ playerName: 'Ari' }), create: vi.fn() };
    const resolveApi = async () => api;
    const { result } = renderHook(() => useGame(resolveApi, sessions, true));
    await waitFor(() => expect(result.current.phase).toBe('ready'));

    act(() => { result.current.submit('look'); });
    await waitFor(() => expect(api.sendCommand).toHaveBeenCalledOnce());
    act(() => receive({ ...event, roomKey: undefined, message: undefined }));
    await waitFor(() => expect(api.getView).toHaveBeenCalledTimes(2));

    expect(result.current.entries.filter((entry) => entry.kind === 'event')).toHaveLength(0);
    expect(result.current.entries.filter((entry) => entry.kind === 'view')).toHaveLength(2);
});

it('shows a concise line when an object changes in the current room', async () => {
    let receive!: (event: GameEvent) => void;
    vi.mocked(subscribeToGameEvents).mockImplementation((callback) => { receive = callback; return () => undefined; });
    const before = { ...hall, objects: [{ name: 'Chalk' }] };
    const after = { ...hall, objects: [] };
    const api: GameApi = { getView: vi.fn().mockResolvedValueOnce(before).mockResolvedValue(after), sendCommand: vi.fn() };
    const sessions: PlayerSessionApi = { getCurrent: async () => ({ playerName: 'Ari' }), create: vi.fn() };
    const resolveApi = async () => api;
    const { result } = renderHook(() => useGame(resolveApi, sessions, true));
    await waitFor(() => expect(result.current.phase).toBe('ready'));

    act(() => receive({ ...event, roomKey: undefined, message: undefined }));

    await waitFor(() => expect(result.current.view).toEqual(after));
    expect(result.current.entries.filter((entry) => entry.kind === 'event')).toMatchObject([
        { text: 'Chalk is no longer here.' },
    ]);
    expect(result.current.entries.filter((entry) => entry.kind === 'view')).toMatchObject([
        { view: after },
    ]);
});

it('resynchronizes after reconnect without adding transport metadata to history', async () => {
    let receive!: (event: GameEvent) => void;
    const stop = vi.fn();
    vi.mocked(subscribeToGameEvents).mockImplementation((callback) => { receive = callback; return stop; });
    const api: GameApi = { getView: vi.fn().mockResolvedValueOnce(views.start).mockResolvedValue(views.corridor), sendCommand: vi.fn() };
    const sessions: PlayerSessionApi = { getCurrent: async () => ({ playerName: 'Ari' }), create: vi.fn() };
    const resolveApi = async () => api;
    const { result, unmount } = renderHook(() => useGame(resolveApi, sessions, true));
    await waitFor(() => expect(result.current.phase).toBe('ready'));
    act(() => receive({ ...event, type: 'resync-required' }));
    await waitFor(() => expect(result.current.view).toEqual(views.corridor));
    expect(result.current.entries.some((entry) => entry.kind === 'event')).toBe(false);
    unmount(); expect(stop).toHaveBeenCalledTimes(1);
});

it('keeps commands enabled when an NPC refresh fails and updates the room on the next poll (E06-06, E13-08)', async () => {
    vi.useFakeTimers();
    let receive!: (event: GameEvent) => void;
    vi.mocked(subscribeToGameEvents).mockImplementation((callback) => { receive = callback; return () => undefined; });
    const before = { ...hall, interactions: ['Talk to Hall Monitor'] };
    const after = { ...before, npcs: [], interactions: [] };
    const api: GameApi = {
        getView: vi.fn().mockResolvedValueOnce(before).mockRejectedValueOnce(new Error('View unavailable')).mockResolvedValue(after),
        sendCommand: vi.fn(),
    };
    const sessions: PlayerSessionApi = { getCurrent: async () => ({ playerName: 'Ari' }), create: vi.fn() };
    const resolveApi = async () => api;
    const { result } = renderHook(() => useGame(resolveApi, sessions, true));
    await act(async () => {});

    await act(async () => receive(event));
    expect(result.current.diagnosticIssue?.operation).toBe('refreshView');
    expect(result.current.phase).toBe('ready');
    expect(result.current.view).toEqual(before);

    await act(async () => { await vi.advanceTimersByTimeAsync(5000); });
    expect(result.current.view).toEqual(after);
    expect(result.current.entries.filter((entry) => entry.kind === 'view')).toMatchObject([{ view: after }]);
    expect(result.current.diagnosticIssue).toBeUndefined();
    expect(api.sendCommand).not.toHaveBeenCalled();
});

it('keeps the newer pushed NPC list when an earlier poll finishes late', async () => {
    vi.useFakeTimers();
    let receive!: (event: GameEvent) => void;
    let finishPoll!: (view: GameView) => void;
    vi.mocked(subscribeToGameEvents).mockImplementation((callback) => { receive = callback; return () => undefined; });
    const after = { ...hall, npcs: [], interactions: [] };
    const api: GameApi = {
        getView: vi.fn().mockResolvedValueOnce(hall)
            .mockImplementationOnce(() => new Promise((resolve) => { finishPoll = resolve; }))
            .mockResolvedValue(after),
        sendCommand: vi.fn(),
    };
    const sessions: PlayerSessionApi = { getCurrent: async () => ({ playerName: 'Ari' }), create: vi.fn() };
    const resolveApi = async () => api;
    const { result } = renderHook(() => useGame(resolveApi, sessions, true));
    await act(async () => {});

    await act(async () => { await vi.advanceTimersByTimeAsync(5000); });
    await act(async () => receive(event));
    expect(result.current.view).toEqual(after);

    await act(async () => finishPoll(hall));
    expect(result.current.view).toEqual(after);
    expect(result.current.entries.filter((entry) => entry.kind === 'view')).toMatchObject([{ view: after }]);
});

it('cancels a stale refresh when a command starts so it cannot overwrite the newer result', async () => {
    let receive!: (event: GameEvent) => void;
    let finishOld!: (view: typeof views.start) => void;
    vi.mocked(subscribeToGameEvents).mockImplementation((callback) => { receive = callback; return () => undefined; });
    const getView = vi.fn<GameApi['getView']>().mockResolvedValueOnce(views.start)
        .mockImplementationOnce(() => new Promise((resolve) => { finishOld = resolve; }))
        .mockResolvedValue(views.corridor);
    const api: GameApi = { getView, sendCommand: vi.fn().mockResolvedValue({ status: 'ok', message: 'Moved.', view: views.corridor }) };
    const sessions: PlayerSessionApi = { getCurrent: async () => ({ playerName: 'Ari' }), create: vi.fn() };
    const resolveApi = async () => api;
    const { result } = renderHook(() => useGame(resolveApi, sessions, true));
    await waitFor(() => expect(result.current.phase).toBe('ready'));
    act(() => receive(event));
    await waitFor(() => expect(getView).toHaveBeenCalledTimes(2));
    act(() => { result.current.submit('go north'); });
    await waitFor(() => expect(result.current.view).toEqual(views.corridor));
    expect(getView.mock.calls[1]?.[0]?.aborted).toBe(true);
    await act(async () => { finishOld(views.start); });
    expect(result.current.view).toEqual(views.corridor);
    expect(api.sendCommand).toHaveBeenCalledTimes(1);
});
