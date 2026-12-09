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

it('refreshes only the visible clock from the server and preserves it when refreshing fails (E08-06)', async () => {
    vi.useFakeTimers();
    const request = vi.fn<typeof fetch>()
        .mockResolvedValueOnce(Response.json(views.start))
        .mockResolvedValueOnce(Response.json({ ...views.corridor, gameTime: { day: 2, time: '00:01' } }))
        .mockResolvedValueOnce(new Response(null, { status: 502 }));
    const api = createHttpGameApi(request);
    render(<App resolveApi={async () => api} />);
    await act(async () => {});

    expect(screen.getByText('Day 1 · 08:15')).toBeTruthy();
    const log = within(screen.getByRole('log'));
    const history = screen.getByRole('log').textContent;
    await act(async () => { await vi.advanceTimersByTimeAsync(5000); });

    expect(screen.getByText('Day 2 · 00:01')).toBeTruthy();
    expect(log.getByText(views.start.location.name)).toBeTruthy();
    expect(screen.getByRole('log').textContent).toBe(history);
    await act(async () => { await vi.advanceTimersByTimeAsync(5000); });

    expect(screen.getByText('Day 2 · 00:01')).toBeTruthy();
    expect(screen.getByRole<HTMLInputElement>('textbox', { name: 'Command' }).readOnly).toBe(false);
    expect(request.mock.calls.map(([url]) => url)).toEqual(Array(3).fill('/api/game/view'));
});
