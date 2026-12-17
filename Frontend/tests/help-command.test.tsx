// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import App from '../src/App';
import { createHttpGameApi } from '../src/api/client';
import type { PlayerSessionApi } from '../src/api/session';
import views from '../src/mocks/views.json';
import { helpText } from '../src/content/help.en';
import { asciiMapFloors } from '../src/content/map.en';
import { uiText } from '../src/components/uiText';

const signedInSession: PlayerSessionApi = {
    getCurrent: async () => ({ playerName: 'Test player' }),
    create: async (playerName) => ({ playerName }),
};

afterEach(() => {
    cleanup();
    vi.useRealTimers();
    window.sessionStorage.removeItem('textadventure-map-unavailable:test player');
    vi.unstubAllGlobals();
});

it.each(['map', ' Map ', 'MAP', 'show map', 'open map'])('opens the fallback map for "%s" when the diagram is unavailable (E13-03, E13-04)', async (command) => {
    const request = vi.fn<typeof fetch>().mockResolvedValue(Response.json(views.start));
    const mapRequest = vi.fn<typeof fetch>().mockResolvedValue(new Response(null, { status: 503 }));
    vi.stubGlobal('fetch', mapRequest);
    const api = createHttpGameApi(request);
    render(<App resolveApi={async () => api} sessionApi={signedInSession} />);
    await screen.findByText(views.start.location.name);

    fireEvent.change(screen.getByLabelText('Command'), { target: { value: command } });
    fireEvent.click(screen.getByRole('button', { name: 'Send' }));

    const map = await screen.findByRole('region', { name: 'School map' });
    expect(map.querySelector('pre')?.textContent).toBe(asciiMapFloors.eg);
    const rows = asciiMapFloors.eg.split(/\r?\n/);
    const startColumn = rows.find(row => row.includes('00 01 02'))!.indexOf('25');
    expect(rows.find(row => row.startsWith(' 21 '))?.[startColumn]).toBe('@');
    expect(map.querySelector('pre')?.textContent).toContain('│WU');
    expect(map.querySelector('pre')?.textContent).not.toContain('#WV');
    expect(screen.queryByRole('button', { name: 'Show map' })).toBeNull();
    expect(screen.queryByRole('button', { name: 'Hide map' })).toBeNull();
    expect(mapRequest.mock.calls.map(([url]) => url)).toEqual(['/api/game/map?floor=eg']);
    expect(request.mock.calls.map(([url]) => url)).toEqual(['/api/game/view']);
});

it('refreshes only the visible floor and stops after hide map (E13-03, E13-04)', async () => {
    vi.useFakeTimers();
    const request = vi.fn<typeof fetch>().mockResolvedValueOnce(Response.json(views.start));
    const mapRequest = vi.fn<typeof fetch>()
        .mockResolvedValueOnce(Response.json({ floor: 'eg', content: 'Ground floor @' }))
        .mockResolvedValueOnce(Response.json({ floor: 'eg', content: 'Updated @' }))
        .mockResolvedValueOnce(Response.json({ floor: 'og', content: 'Upper floor' }));
    vi.stubGlobal('fetch', mapRequest);
    const api = createHttpGameApi(request);
    render(<App resolveApi={async () => api} sessionApi={signedInSession} />);
    await act(async () => {});
    expect(mapRequest).not.toHaveBeenCalled();
    async function submit(command: string) {
        fireEvent.change(screen.getByLabelText('Command'), { target: { value: command } });
        fireEvent.click(screen.getByRole('button', { name: 'Send' }));
        await act(async () => {});
    }
    await submit('map');
    expect(screen.getByText('Ground floor @')).toBeTruthy();
    await act(async () => { await vi.advanceTimersByTimeAsync(2000); });
    expect(screen.getByText('Updated @')).toBeTruthy();
    await submit('map og');
    expect(screen.getByText('Upper floor')).toBeTruthy();
    await submit('hide map');
    await act(async () => { await vi.advanceTimersByTimeAsync(2500); });
    expect(mapRequest.mock.calls.map(([url]) => url)).toEqual([
        '/api/game/map?floor=eg', '/api/game/map?floor=eg', '/api/game/map?floor=og',
    ]);
    expect(request.mock.calls.map(([url]) => url)).toEqual(['/api/game/view']);
});

it('aborts an open map request when the player signs out', async () => {
    const request = vi.fn<typeof fetch>().mockResolvedValueOnce(Response.json(views.start));
    const mapRequest = vi.fn<typeof fetch>().mockImplementation((_, init) => new Promise<Response>((_, reject) => {
        init?.signal?.addEventListener('abort', () => reject(init.signal?.reason), { once: true });
    }));
    vi.stubGlobal('fetch', mapRequest);
    const api = createHttpGameApi(request);
    render(<App resolveApi={async () => api} sessionApi={{ ...signedInSession, logout: async () => {} }} />);
    await screen.findByText(views.start.location.name);
    fireEvent.change(screen.getByLabelText('Command'), { target: { value: 'map' } });
    fireEvent.click(screen.getByRole('button', { name: 'Send' }));
    const signal = mapRequest.mock.calls[0][1]?.signal;
    expect(signal?.aborted).toBe(false);
    const dialog = document.querySelector('dialog')!;
    dialog.showModal = () => { dialog.open = true; };
    dialog.close = () => { dialog.open = false; };
    fireEvent.click(screen.getByRole('button', { name: uiText.logout }));
    fireEvent.click(within(dialog).getByRole('button', { name: uiText.logout }));
    expect(screen.queryByRole('region', { name: 'School map' })).toBeNull();
    expect(signal?.aborted).toBe(true);
});

it('switches and closes the persistent map panel using only commands', async () => {
    const request = vi.fn<typeof fetch>()
        .mockResolvedValueOnce(Response.json(views.start))
        .mockImplementation(() => Promise.resolve(Response.json({ status: 'ok', message: 'You look around.', view: views.start })));
    vi.stubGlobal('fetch', vi.fn<typeof fetch>().mockRejectedValue(new Error('offline')));
    const api = createHttpGameApi(request);
    render(<App resolveApi={async () => api} sessionApi={signedInSession} />);
    await screen.findByText(views.start.location.name);

    fireEvent.change(screen.getByLabelText('Command'), { target: { value: 'look' } });
    fireEvent.click(screen.getByRole('button', { name: 'Send' }));
    await within(screen.getByRole('log')).findByText('You look around.');

    fireEvent.change(screen.getByLabelText('Command'), { target: { value: 'show map' } });
    fireEvent.click(screen.getByRole('button', { name: 'Send' }));

    const map = await screen.findByRole('region', { name: 'School map' });
    expect(map.querySelector('pre')?.textContent).toBe(asciiMapFloors.eg);

    fireEvent.change(screen.getByLabelText('Command'), { target: { value: 'map og' } });
    fireEvent.click(screen.getByRole('button', { name: 'Send' }));
    expect(map.querySelector('pre')?.textContent).toBe(asciiMapFloors.og);

    fireEvent.change(screen.getByLabelText('Command'), { target: { value: 'look again' } });
    fireEvent.click(screen.getByRole('button', { name: 'Send' }));
    await within(screen.getByRole('log')).findByText('You look around.');
    expect(screen.getByRole('region', { name: 'School map' })).toBeTruthy();

    fireEvent.change(screen.getByLabelText('Command'), { target: { value: 'hide map' } });
    fireEvent.click(screen.getByRole('button', { name: 'Send' }));
    expect(screen.queryByRole('region', { name: 'School map' })).toBeNull();
    expect(request.mock.calls.map(([url]) => url)).toEqual([
        '/api/game/view', '/api/game/commands', '/api/game/commands',
    ]);
});

it('closes and disables the map after leaving the starting room', async () => {
    const request = vi.fn<typeof fetch>()
        .mockResolvedValueOnce(Response.json(views.start))
        .mockResolvedValueOnce(Response.json({ status: 'ok', message: 'Moved east.', view: views.corridor }))
        .mockResolvedValueOnce(Response.json(views.corridor))
        .mockResolvedValueOnce(Response.json({ status: 'ok', message: 'Moved west.', view: views.start }));
    vi.stubGlobal('fetch', vi.fn<typeof fetch>().mockRejectedValue(new Error('offline')));
    const api = createHttpGameApi(request);
    const app = render(<App resolveApi={async () => api} sessionApi={signedInSession} />);
    await screen.findByText(views.start.location.name);

    fireEvent.change(screen.getByLabelText('Command'), { target: { value: 'map' } });
    fireEvent.click(screen.getByRole('button', { name: 'Send' }));
    expect(await screen.findByRole('region', { name: 'School map' })).toBeTruthy();

    fireEvent.change(screen.getByLabelText('Command'), { target: { value: 'go east' } });
    fireEvent.click(screen.getByRole('button', { name: 'Send' }));
    await screen.findByText(views.corridor.location.name);
    await waitFor(() => expect(screen.queryByRole('region', { name: 'School map' })).toBeNull());

    fireEvent.change(screen.getByLabelText('Command'), { target: { value: 'map' } });
    fireEvent.click(screen.getByRole('button', { name: 'Send' }));
    expect(await screen.findByText(uiText.mapUnavailable)).toBeTruthy();
    expect(screen.queryByRole('region', { name: 'School map' })).toBeNull();

    app.unmount();
    render(<App resolveApi={async () => api} sessionApi={signedInSession} />);
    await screen.findByText(views.corridor.location.name);
    fireEvent.change(screen.getByLabelText('Command'), { target: { value: 'map' } });
    fireEvent.click(screen.getByRole('button', { name: 'Send' }));
    expect(await screen.findByText(uiText.mapUnavailable)).toBeTruthy();
    expect(screen.queryByRole('region', { name: 'School map' })).toBeNull();

    fireEvent.change(screen.getByLabelText('Command'), { target: { value: 'go west' } });
    fireEvent.click(screen.getByRole('button', { name: 'Send' }));
    await screen.findByText(views.start.location.name);
    fireEvent.change(screen.getByLabelText('Command'), { target: { value: 'show map' } });
    fireEvent.click(screen.getByRole('button', { name: 'Send' }));
    expect(await screen.findByText(uiText.mapUnavailable)).toBeTruthy();
    expect(screen.queryByRole('region', { name: 'School map' })).toBeNull();
    expect(request.mock.calls.map(([url]) => url)).toEqual([
        '/api/game/view', '/api/game/commands', '/api/game/view', '/api/game/commands',
    ]);
});

it.each([
    { name: 'Main Hall' },
    { name: 'School Entrance', roomKey: 'main-hall' },
])('allows the map on every Main Hall visit when displayed as "$name" (E13-03, E13-04)', async (location) => {
    const mainHall = { ...views.start, location: { ...views.start.location, ...location } };
    const request = vi.fn<typeof fetch>()
        .mockResolvedValueOnce(Response.json(views.start))
        .mockResolvedValueOnce(Response.json({ status: 'ok', message: 'Entered the hall.', view: mainHall }))
        .mockResolvedValueOnce(Response.json({ status: 'ok', message: 'Left the hall.', view: views.corridor }))
        .mockResolvedValueOnce(Response.json({ status: 'ok', message: 'Returned to the hall.', view: mainHall }))
        .mockResolvedValueOnce(Response.json(mainHall));
    vi.stubGlobal('fetch', vi.fn<typeof fetch>().mockRejectedValue(new Error('offline')));
    const api = createHttpGameApi(request);
    const app = render(<App resolveApi={async () => api} sessionApi={signedInSession} />);
    await screen.findByText(views.start.location.name);

    function submit(command: string) {
        fireEvent.change(screen.getByLabelText('Command'), { target: { value: command } });
        fireEvent.click(screen.getByRole('button', { name: 'Send' }));
    }

    submit('go east');
    await screen.findByText(mainHall.location.name);
    expect(screen.queryByRole('region', { name: 'School map' })).toBeNull();
    submit('map');
    await screen.findByRole('region', { name: 'School map' });

    submit('go north');
    await screen.findByText(views.corridor.location.name);
    await waitFor(() => expect(screen.queryByRole('region', { name: 'School map' })).toBeNull());
    submit('map');
    expect(screen.getByText(uiText.mapUnavailable)).toBeTruthy();

    submit('go south');
    await screen.findByText(mainHall.location.name);
    submit('map og');
    const map = await screen.findByRole('region', { name: 'School map' });
    expect(map.querySelector('pre')?.textContent).toBe(asciiMapFloors.og);

    app.unmount();
    render(<App resolveApi={async () => api} sessionApi={signedInSession} />);
    await screen.findByText(mainHall.location.name);
    submit('map');
    await screen.findByRole('region', { name: 'School map' });
    expect(request.mock.calls.map(([url]) => url)).toEqual([
        '/api/game/view', '/api/game/commands', '/api/game/commands', '/api/game/commands', '/api/game/view',
    ]);
});

it.each([
    { name: 'Main Hall OG' },
    { name: 'Upper Hall', roomKey: 'og-main-hall' },
])('opens the upper-floor map in Main Hall OG when displayed as "$name" (E13-03, E13-04)', async (location) => {
    const upperHall = { ...views.start, location: { ...views.start.location, ...location } };
    const request = vi.fn<typeof fetch>()
        .mockResolvedValueOnce(Response.json(views.start))
        .mockResolvedValueOnce(Response.json({ status: 'ok', message: 'Took the stairs.', view: upperHall }));
    vi.stubGlobal('fetch', vi.fn<typeof fetch>().mockRejectedValue(new Error('offline')));
    const api = createHttpGameApi(request);
    render(<App resolveApi={async () => api} sessionApi={signedInSession} />);
    await screen.findByText(views.start.location.name);

    function submit(command: string) {
        fireEvent.change(screen.getByLabelText('Command'), { target: { value: command } });
        fireEvent.click(screen.getByRole('button', { name: 'Send' }));
    }

    submit('go east');
    await screen.findByText(upperHall.location.name);
    submit('map');
    const map = await screen.findByRole('region', { name: 'School map' });
    expect(map.querySelector('pre')?.textContent).toBe(asciiMapFloors.og);
    submit('map eg');
    await waitFor(() => expect(screen.getByRole('region', { name: 'School map' }).querySelector('pre')?.textContent).toBe(asciiMapFloors.eg));
});

it.each(['help', ' Help ', 'HELP'])('shows player instructions for "%s" without requesting API help or submitting an action (E13-11)', async (command) => {
    const request = vi.fn<typeof fetch>()
        .mockResolvedValueOnce(Response.json(views.start))
        .mockResolvedValue(Response.json({ message: 'GET /api/help - API documentation. Authorization: Bearer token' }));
    vi.stubGlobal('fetch', request);
    const api = createHttpGameApi(request);
    render(<App resolveApi={async () => api} sessionApi={signedInSession} />);
    await screen.findByText(views.start.location.name);

    fireEvent.change(screen.getByLabelText('Command'), { target: { value: command } });
    fireEvent.click(screen.getByRole('button', { name: 'Send' }));

    const log = within(screen.getByRole('log'));
    expect((await log.findByText(/How to play/)).textContent).toBe(helpText.guide);
    expect(log.queryByText(/API documentation|Authorization|\/api\//)).toBeNull();
    expect(request.mock.calls.map(([url]) => url)).toEqual(['/api/game/view']);
});
