// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import App from '../src/App';
import { createHttpGameApi } from '../src/api/client';
import type { PlayerSessionApi } from '../src/api/session';
import views from '../src/mocks/views.json';
import { helpText } from '../src/content/help.en';
import { asciiMap, asciiMapFloors } from '../src/content/map.en';

const signedInSession: PlayerSessionApi = {
    getCurrent: async () => ({ playerName: 'Test player' }),
    create: async (playerName) => ({ playerName }),
};

afterEach(() => {
    cleanup();
    vi.unstubAllGlobals();
});

it.each(['map', ' Map ', 'MAP'])('shows the schematic ASCII map for "%s" without sending a game command (E13-03, E13-04)', async (command) => {
    const request = vi.fn<typeof fetch>().mockResolvedValue(Response.json(views.start));
    vi.stubGlobal('fetch', request);
    const api = createHttpGameApi(request);
    render(<App resolveApi={async () => api} sessionApi={signedInSession} />);
    await screen.findByText(views.start.location.name);

    fireEvent.change(screen.getByLabelText('Command'), { target: { value: command } });
    fireEvent.click(screen.getByRole('button', { name: 'Send' }));

    expect(await within(screen.getByRole('log')).findByText((_, element) => element?.tagName === 'P' && element.textContent === asciiMap)).toBeTruthy();
    expect(request.mock.calls.map(([url]) => url)).toEqual(['/api/game/view']);
});

it('opens the persistent ASCII map panel from the visible button', async () => {
    const request = vi.fn<typeof fetch>()
        .mockResolvedValueOnce(Response.json(views.start))
        .mockImplementation(() => Promise.resolve(Response.json({ status: 'ok', message: 'You look around.', view: views.start })));
    vi.stubGlobal('fetch', request);
    const api = createHttpGameApi(request);
    render(<App resolveApi={async () => api} sessionApi={signedInSession} />);
    await screen.findByText(views.start.location.name);

    fireEvent.change(screen.getByLabelText('Command'), { target: { value: 'look' } });
    fireEvent.click(screen.getByRole('button', { name: 'Send' }));
    await within(screen.getByRole('log')).findByText('You look around.');

    fireEvent.click(screen.getByRole('button', { name: 'Show map' }));

    const map = await screen.findByRole('region', { name: 'School map' });
    expect(map.querySelector('pre')?.textContent).toBe(asciiMapFloors.eg);
    expect(screen.getByRole('button', { name: 'Hide map' }).getAttribute('aria-expanded')).toBe('true');

    fireEvent.click(within(map).getByRole('button', { name: 'Upper floor (OG)' }));
    expect(map.querySelector('pre')?.textContent).toBe(asciiMapFloors.og);
    fireEvent.click(within(map).getByRole('button', { name: 'Ground floor (EG)' }));
    expect(map.querySelector('pre')?.textContent).toBe(asciiMapFloors.eg);

    fireEvent.change(screen.getByLabelText('Command'), { target: { value: 'look again' } });
    fireEvent.click(screen.getByRole('button', { name: 'Send' }));
    await within(screen.getByRole('log')).findByText('You look around.');
    expect(screen.getByRole('region', { name: 'School map' })).toBeTruthy();

    fireEvent.click(screen.getByRole('button', { name: 'Hide map' }));
    expect(screen.queryByRole('region', { name: 'School map' })).toBeNull();
    expect(request.mock.calls.map(([url]) => url)).toEqual([
        '/api/game/view', '/api/game/commands', '/api/game/commands',
    ]);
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
