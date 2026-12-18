// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import App from '../src/App';
import { createHttpGameApi } from '../src/api/client';
import { createPlayerSessionApi, getPlayerSessionToken, SessionRequestError } from '../src/api/session';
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
    const start = vi.fn(async () => false);
    render(
        <GameScreen
            entries={[]}
            phase="offline"
            fixtureMode={false}
            session={null}
            sessionRequired
            diagnosticIssue={{ operation: 'startSession', reason: 'failed', httpStatus: 503 }}
            onStartSession={start}
            onCommand={() => false}
            onRetry={() => undefined}
        />,
    );

    expect(screen.getByRole('alert').textContent).toBe(uiText.login.failed);
    fireEvent.change(screen.getByLabelText(uiText.playerName), { target: { value: 'Ari' } });
    const retry = screen.getByRole<HTMLButtonElement>('button', { name: uiText.startGame });
    expect(retry.disabled).toBe(false);
    fireEvent.click(retry);
    expect(start).toHaveBeenCalledExactlyOnceWith('Ari');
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
    const start = screen.getByRole<HTMLButtonElement>('button', { name: uiText.signIn.guest });
    fireEvent.change(screen.getByLabelText(uiText.playerName), { target: { value: 'Ari' } });
    await vi.waitFor(() => expect(start.disabled).toBe(false));
    fireEvent.click(start);
    await vi.waitFor(() => expect(gameRequest).toHaveBeenCalledTimes(1));
    expect(log.queryByText(views.start.location.name)).toBeNull();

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
    expect(log.getByRole('heading', { name: uiText.welcome.title })).toBeTruthy();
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
    fireEvent.click(screen.getByRole('button', { name: uiText.signIn.guest }));
    await vi.waitFor(() => expect(gameRequest).toHaveBeenCalledTimes(2));
    expect(log.queryByText(views.corridor.location.name)).toBeNull();
    expect(gameRequest.mock.calls[1]?.[1]?.headers).toMatchObject({ Authorization: 'Bearer second-session' });
    // Let React commit the new guest session (and its pagehide listener) before the page is hidden.
    await act(async () => {});
    fireEvent(window, new Event('pagehide'));
    expect(getPlayerSessionToken(storage)).toBeUndefined();
    expect(sessionRequest).toHaveBeenCalledWith('/api/sessions/current', expect.objectContaining({
        method: 'DELETE', headers: { Authorization: 'Bearer second-session' }, keepalive: true,
    }));
    storage.clear();
});

it('asks for a name only after the school account is verified and allows a taken name to be retried', async () => {
    const signIn = vi.fn()
        .mockRejectedValueOnce(new SessionRequestError('Name required', 409, 'PLAYER_NAME_REQUIRED'))
        .mockRejectedValueOnce(new SessionRequestError('Name taken', 409, 'PLAYER_NAME_TAKEN'))
        .mockResolvedValueOnce({ playerName: 'Available' });
    const api = createHttpGameApi(vi.fn<typeof fetch>().mockResolvedValue(Response.json(views.start)));
    render(<App resolveApi={async () => api} sessionApi={{ getCurrent: async () => null, create: vi.fn(), signIn }} />);
    const login = within(screen.getByRole('region', { name: uiText.login.title }));
    fireEvent.click(await login.findByRole('button', { name: uiText.signIn.schoolMode }));
    expect(screen.queryByLabelText(uiText.playerName)).toBeNull();
    const username = login.getByLabelText(uiText.signIn.username);
    username.focus();
    fireEvent.click(username);
    expect(document.activeElement).toBe(username);
    fireEvent.change(username, { target: { value: 'student' } });
    fireEvent.change(screen.getByLabelText(uiText.signIn.password), { target: { value: 'test-password' } });
    fireEvent.click(screen.getByRole('button', { name: uiText.signIn.submit }));

    const name = await screen.findByLabelText(uiText.playerName);
    fireEvent.change(name, { target: { value: 'Taken' } });
    fireEvent.click(screen.getByRole('button', { name: uiText.signIn.finish }));
    expect((await screen.findByRole('alert')).textContent).toBe(uiText.signIn.errors.PLAYER_NAME_TAKEN);
    fireEvent.change(name, { target: { value: 'Available' } });
    fireEvent.click(screen.getByRole('button', { name: uiText.signIn.finish }));
    await screen.findByRole('heading', { name: views.start.location.name });
    expect(signIn.mock.calls.map((call) => call[1])).toEqual([undefined, 'Taken', 'Available']);
    expect(screen.queryByLabelText(uiText.signIn.password)).toBeNull();
});
