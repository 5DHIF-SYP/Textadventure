// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import App from '../src/App';
import type { PlayerSessionApi } from '../src/api/session';
import views from '../src/mocks/views.json';

const signedInSession: PlayerSessionApi = {
    getCurrent: async () => ({ playerName: 'Test player' }),
    create: async (playerName) => ({ playerName }),
};

afterEach(() => {
    cleanup();
    vi.unstubAllGlobals();
});

it('shows the requested help in the conversation without submitting a gameplay action (E13-11)', async () => {
    const request = vi.fn<typeof fetch>()
        .mockResolvedValueOnce(Response.json(views.start))
        .mockResolvedValueOnce(Response.json({ message: 'Gameplay instructions from the server.' }));
    vi.stubGlobal('fetch', request);
    render(<App sessionApi={signedInSession} />);
    await screen.findByText(views.start.location.name);

    fireEvent.change(screen.getByLabelText('Command'), { target: { value: ' Help ' } });
    fireEvent.click(screen.getByRole('button', { name: 'Send' }));

    const log = within(screen.getByRole('log'));
    expect(await log.findByText(/Gameplay instructions from the server/)).toBeTruthy();
    expect(log.getByText('Help')).toBeTruthy();
    expect(request.mock.calls.map(([url]) => url)).toEqual(['/api/game/view', '/api/help']);
});
