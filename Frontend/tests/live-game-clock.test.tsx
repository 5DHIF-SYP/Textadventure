// @vitest-environment jsdom
import { act, cleanup, render, screen, within } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import App from '../src/App';
import { createHttpGameApi } from '../src/api/client';
import views from '../src/mocks/views.json';

afterEach(() => {
    cleanup();
    vi.useRealTimers();
});

it('ticks between polls, rolls over at midnight, and corrects itself from the server (#71)', async () => {
    vi.useFakeTimers();
    const request = vi.fn<typeof fetch>()
        .mockResolvedValueOnce(Response.json({ ...views.start, gameTime: { day: 1, time: '23:59' } }))
        .mockResolvedValueOnce(Response.json({ ...views.corridor, gameTime: { day: 2, time: '00:01' } }))
        .mockResolvedValueOnce(new Response(null, { status: 502 }));
    const api = createHttpGameApi(request);
    render(<App resolveApi={async () => api} />);
    await act(async () => {});

    expect(screen.getByText('Day 1 · 23:59')).toBeTruthy();
    const log = within(screen.getByRole('log'));
    const history = screen.getByRole('log').textContent;
    await act(async () => { await vi.advanceTimersByTimeAsync(834); });
    expect(screen.getByText('Day 2 · 00:00')).toBeTruthy();
    expect(request).toHaveBeenCalledTimes(1);
    await act(async () => { await vi.advanceTimersByTimeAsync(4166); });

    expect(screen.getByText('Day 2 · 00:01')).toBeTruthy();
    expect(log.getByText(views.start.location.name)).toBeTruthy();
    expect(screen.getByRole('log').textContent).toBe(history);
    await act(async () => { await vi.advanceTimersByTimeAsync(5010); });

    expect(screen.getByText('Day 2 · 00:07')).toBeTruthy();
    expect(screen.getByRole<HTMLInputElement>('textbox', { name: 'Command' }).readOnly).toBe(false);
    expect(request.mock.calls.map(([url]) => url)).toEqual(Array(3).fill('/api/game/view'));
});
