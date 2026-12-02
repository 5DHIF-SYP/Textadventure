// @vitest-environment jsdom
import { act, cleanup, renderHook, waitFor } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { subscribeToGameEvents } from '../src/api/events';
import type { GameEvent } from '../src/api/events';
import type { GameApi } from '../src/api/types';
import type { PlayerSessionApi } from '../src/api/session';
import { useGame } from '../src/game/useGame';
import views from '../src/mocks/views.json';

vi.mock('../src/api/events', () => ({ subscribeToGameEvents: vi.fn() }));
afterEach(() => { cleanup(); vi.clearAllMocks(); });
const event: GameEvent = { protocolVersion: 1, streamId: '12345678-1234-1234-1234-123456789abc', sequence: 1,
    type: 'state-changed', notificationId: '87654321-1234-1234-1234-123456789abc', emittedAt: '2026-12-02T12:00:00Z' };

it('defers/coalesces invalidations during a command, refreshes the authorized view and never resends commands', async () => {
    let receive!: (event: GameEvent) => void;
    vi.mocked(subscribeToGameEvents).mockImplementation((callback) => { receive = callback; return () => undefined; });
    let finish!: (value: Awaited<ReturnType<GameApi['sendCommand']>>) => void;
    const api: GameApi = { getView: vi.fn().mockResolvedValueOnce(views.start).mockResolvedValue(views.corridor),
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
    await waitFor(() => expect(result.current.view).toEqual(views.corridor));
    expect(api.getView).toHaveBeenCalledTimes(2);
    expect(api.sendCommand).toHaveBeenCalledTimes(1);
    expect(result.current.entries.filter((entry) => entry.kind === 'event')).toHaveLength(1);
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
