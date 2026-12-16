// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import App from '../src/App';
import { createHttpGameApi } from '../src/api/client';
import { createPlayerSessionApi } from '../src/api/session';
import views from '../src/mocks/views.json';

afterEach(cleanup);

it('E01/E13: forwards natural text unchanged, shows processing and server AI failures without retry', async () => {
    let finish!: (response: Response) => void;
    const request = vi.fn<typeof fetch>().mockResolvedValueOnce(Response.json(views.start))
        .mockImplementationOnce(() => new Promise((resolve) => { finish = resolve; }))
        .mockResolvedValueOnce(Response.json({ status: 'rejected', code: 'AI_UNAVAILABLE',
            message: 'The interpreter is unavailable. Try a simple command such as look.' }));
    const api = createHttpGameApi(request, () => 'test-session-token');
    render(<App resolveApi={async () => api} />);
    const log = within(screen.getByRole('log'));
    await log.findByText(views.start.location.name);
    const text = '  Could you walk to the right for me, please?  ';
    fireEvent.change(screen.getByLabelText('Command'), { target: { value: text } });
    fireEvent.click(screen.getByRole('button', { name: 'Send' }));
    expect(screen.getByRole('status').textContent).toBe('Processing command…');
    await waitFor(() => expect(request.mock.calls[1]?.[1]?.body).toBe(JSON.stringify({ text })));
    await act(async () => { finish(Response.json({ status: 'ok', message: 'You walk east.', view: views.corridor })); });
    expect(await log.findByText('You walk east.')).toBeTruthy();
    fireEvent.change(screen.getByLabelText('Command'), { target: { value: 'Could you do that other thing?' } });
    fireEvent.click(screen.getByRole('button', { name: 'Send' }));
    expect(await log.findByText(/The interpreter is unavailable/)).toBeTruthy();
    expect(screen.getByRole('status').textContent).toBe('');
    expect(request.mock.calls.map(([url]) => url)).toEqual(['/api/game/view', '/api/game/commands', '/api/game/commands']);
    expect(screen.getByRole<HTMLInputElement>('textbox', { name: 'Command' }).readOnly).toBe(false);
});

it('E10-05: accepts the real session envelope before enrollment and the initial view', async () => {
    const values = new Map<string, string>();
    const storage: Storage = { get length() { return values.size; },
        clear: () => values.clear(), key: (index) => [...values.keys()][index] ?? null,
        getItem: (key) => values.get(key) ?? null,
        setItem: (key, value) => { values.set(key, value); },
        removeItem: (key) => { values.delete(key); } };
    const request = vi.fn<typeof fetch>().mockResolvedValueOnce(Response.json({
        player: { id: 'player-1', playerName: 'Ari' }, token: 'test-secret', expiresAt: '2027-01-01T00:00:00Z',
    }, { status: 201 })).mockResolvedValueOnce(new Response(null, { status: 204 })).mockResolvedValueOnce(Response.json(views.start));
    const sessions = createPlayerSessionApi(request, storage);
    const api = createHttpGameApi(request, () => values.get('textadventure-player-session-token'));
    render(<App resolveApi={async () => api} sessionApi={sessions} />);
    fireEvent.change(await screen.findByLabelText('Player name'), { target: { value: 'Ari' } });
    fireEvent.click(screen.getByRole('button', { name: 'Join as a guest' }));
    await vi.waitFor(() => expect(request).toHaveBeenCalledTimes(3));
    expect(within(screen.getByRole('log')).queryByText(views.start.location.name)).toBeNull();
    expect(request.mock.calls.map(([url]) => url)).toEqual(['/api/sessions', '/api/game/start', '/api/game/view']);
    expect(new Headers(request.mock.calls[1]?.[1]?.headers).get('Authorization')).toBe('Bearer test-secret');
});
