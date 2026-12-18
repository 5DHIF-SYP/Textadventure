// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import App from '../src/App';
import { createHttpGameApi } from '../src/api/client';
import type { PlayerSessionApi } from '../src/api/session';
import views from '../src/mocks/views.json';
import { helpText } from '../src/content/help.en';

const signedInSession: PlayerSessionApi = {
    getCurrent: async () => ({ playerName: 'Test player' }),
    create: async (playerName) => ({ playerName }),
};

afterEach(() => {
    cleanup();
    vi.unstubAllGlobals();
});

it.each(['help', ' Help ', 'HELP'])('shows player instructions for "%s" without requesting API help or submitting an action (E13-11)', async (command) => {
    const request = vi.fn<typeof fetch>()
        .mockResolvedValueOnce(Response.json(views.start))
        .mockResolvedValue(Response.json({ message: 'GET /api/help - API documentation. Authorization: Bearer token' }));
    // The always-visible map loads through the global fetch; keep it apart from the game API mock.
    vi.stubGlobal('fetch', vi.fn<typeof fetch>().mockRejectedValue(new Error('offline')));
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
