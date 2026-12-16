// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import App from '../src/App';
import { createHttpGameApi } from '../src/api/client';
import { createPlayerSessionApi, getPlayerSessionToken } from '../src/api/session';
import { GameScreen } from '../src/components/GameScreen';
import { uiText } from '../src/components/uiText';
import views from '../src/mocks/views.json';

afterEach(cleanup);

it('asks for a player name before showing the game command input (E10-05)', async () => {
    const onStartSession = vi.fn<(name: string) => Promise<boolean>>().mockResolvedValue(true);
    render(
        <GameScreen
            entries={[]}
            phase="ready"
            fixtureMode={false}
            session={null}
            sessionRequired
            connected={false}
            onStartSession={onStartSession}
            onCommand={() => false}
            onRetry={() => undefined}
        />,
    );

    expect(screen.queryByLabelText(uiText.command)).toBeNull();
    fireEvent.change(screen.getByLabelText(uiText.playerName), { target: { value: 'Ari' } });
    fireEvent.click(screen.getByRole('button', { name: uiText.startGame }));

    expect(onStartSession).toHaveBeenCalledExactlyOnceWith('Ari');
});

it('shows the login screen before the name is submitted, then shows welcome until the first command', async () => {
    const request = vi.fn<typeof fetch>()
        .mockResolvedValueOnce(Response.json(views.start))
        .mockResolvedValueOnce(Response.json({ status: 'ok', message: 'You look around.', view: views.start }));
    const api = createHttpGameApi(request);
    render(<App resolveApi={async () => api} sessionApi={{
        getCurrent: async () => null,
        create: async (playerName) => ({ playerName }),
    }} />);
    const logElement = screen.getByRole('log');
    const log = within(logElement);
    expect(log.getByRole('heading', { name: uiText.login.title })).toBeTruthy();
    expect(log.getByLabelText(uiText.playerName)).toBeTruthy();
    expect(log.queryByRole('heading', { name: uiText.welcome.title })).toBeNull();

    await screen.findByLabelText(uiText.playerName);
    fireEvent.change(screen.getByLabelText(uiText.playerName), { target: { value: 'Ari' } });
    const start = screen.getByRole<HTMLButtonElement>('button', { name: uiText.startGame });
    await vi.waitFor(() => expect(start.disabled).toBe(false));
    fireEvent.click(start);

    expect(await log.findByRole('heading', { name: views.start.location.name })).toBeTruthy();
    expect(log.getByRole('heading', { name: uiText.welcome.title })).toBeTruthy();
    expect(log.getByText(uiText.welcome.intro)).toBeTruthy();
    expect(log.getByRole('heading', { name: uiText.welcome.examplesTitle })).toBeTruthy();
    for (const { command } of uiText.welcome.examples) {
        expect(log.getByText(command, { selector: 'code' })).toBeTruthy();
    }
    expect(screen.getByLabelText(uiText.command)).toBeTruthy();

    fireEvent.change(screen.getByLabelText(uiText.command), { target: { value: 'look' } });
    fireEvent.click(screen.getByRole('button', { name: uiText.send }));
    await vi.waitFor(() => expect(log.queryByRole('heading', { name: uiText.welcome.title })).toBeNull());
});

it('shows session errors on the login screen and keeps retry available', () => {
    render(
        <GameScreen
            entries={[]}
            phase="offline"
            fixtureMode={false}
            session={null}
            sessionRequired
            diagnosticIssue={{ operation: 'startSession', reason: 'failed', httpStatus: 503, code: 'UNAVAILABLE', message: 'Session service unavailable.' }}
            onStartSession={vi.fn(async () => false)}
            onCommand={() => false}
            onRetry={() => undefined}
        />,
    );

    expect(screen.getByRole('alert').textContent).toBe('Session service unavailable. (UNAVAILABLE · HTTP 503)');
    fireEvent.change(screen.getByLabelText(uiText.playerName), { target: { value: 'Ari' } });
    expect((screen.getByRole('button', { name: uiText.startGame }) as HTMLButtonElement).disabled).toBe(false);
});

it('logs out to the welcome screen and keeps the previous session out of the next game', async () => {
    const storage = window.sessionStorage;
    const sessionRequest = vi.fn<typeof fetch>()
        .mockResolvedValueOnce(Response.json({ token: 'first-session', player: { playerName: 'Ari' } }))
        .mockResolvedValueOnce(new Response(null, { status: 204 }))
        .mockResolvedValueOnce(new Response(null, { status: 204 }))
        .mockResolvedValueOnce(Response.json({ token: 'second-session', player: { playerName: 'Sam' } }))
        .mockResolvedValueOnce(new Response(null, { status: 204 }));
    const sessionApi = createPlayerSessionApi(sessionRequest, storage);
    const gameRequest = vi.fn<typeof fetch>()
        .mockResolvedValueOnce(Response.json(views.start))
        .mockResolvedValueOnce(Response.json(views.corridor));
    const api = createHttpGameApi(gameRequest, () => getPlayerSessionToken(storage));
    render(<App resolveApi={async () => api} sessionApi={sessionApi} />);
    const logElement = screen.getByRole('log');
    const log = within(logElement);

    await screen.findByLabelText(uiText.playerName);
    const start = screen.getByRole<HTMLButtonElement>('button', { name: uiText.startGame });
    fireEvent.change(screen.getByLabelText(uiText.playerName), { target: { value: 'Ari' } });
    await vi.waitFor(() => expect(start.disabled).toBe(false));
    fireEvent.click(start);
    await log.findByRole('heading', { name: views.start.location.name });

    const dialog = document.querySelector('dialog')!;
    // jsdom does not implement native modal dialog methods.
    dialog.showModal = () => { dialog.open = true; };
    dialog.close = () => { dialog.open = false; };
    const logout = screen.getByRole('button', { name: uiText.logout });
    fireEvent.click(logout);
    const confirmation = within(screen.getByRole('dialog', { name: uiText.logoutConfirmation.title }));
    const cancel = confirmation.getByRole('button', { name: uiText.logoutConfirmation.cancel });
    expect(document.activeElement).toBe(cancel);
    fireEvent.click(cancel);
    expect(screen.queryByRole('dialog')).toBeNull();
    expect(log.getByRole('heading', { name: views.start.location.name })).toBeTruthy();
    expect(getPlayerSessionToken(storage)).toBe('first-session');

    fireEvent.click(logout);
    fireEvent.click(confirmation.getByRole('button', { name: uiText.logout }));
    expect(log.queryByRole('heading', { name: uiText.welcome.title })).toBeNull();
    expect(log.getByRole('heading', { name: uiText.login.title })).toBeTruthy();
    const playerName = screen.getByLabelText<HTMLInputElement>(uiText.playerName);
    expect(playerName.value).toBe('');
    expect(log.queryByText(views.start.location.name)).toBeNull();
    expect(screen.queryByLabelText(uiText.command)).toBeNull();
    expect(getPlayerSessionToken(storage)).toBeUndefined();
    expect(sessionRequest).toHaveBeenCalledWith('/api/sessions/current', expect.objectContaining({
        method: 'DELETE', headers: { Authorization: 'Bearer first-session' },
    }));

    fireEvent.change(playerName, { target: { value: 'Sam' } });
    fireEvent.click(screen.getByRole('button', { name: uiText.startGame }));
    expect(await log.findByRole('heading', { name: views.corridor.location.name })).toBeTruthy();
    expect(gameRequest.mock.calls[1]?.[1]?.headers).toMatchObject({ Authorization: 'Bearer second-session' });
    storage.clear();
});
