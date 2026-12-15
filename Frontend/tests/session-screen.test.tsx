// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen, within } from '@testing-library/react';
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

it('introduces the game before login and puts help first after starting (#55, E13-02, E13-11)', async () => {
    const request = vi.fn<typeof fetch>().mockResolvedValueOnce(Response.json(views.start));
    const api = createHttpGameApi(request);
    render(<App resolveApi={async () => api} sessionApi={{
        getCurrent: async () => null,
        create: async (playerName) => ({ playerName }),
    }} />);
    const logElement = screen.getByRole('log');
    const log = within(logElement);
    expect(log.getByRole('heading', { name: uiText.welcome.title })).toBeTruthy();
    expect(log.getByText(uiText.welcome.intro)).toBeTruthy();
    expect(log.getByText(uiText.welcome.demoStart)).toBeTruthy();
    expect(log.getByRole('heading', { name: uiText.welcome.examplesTitle })).toBeTruthy();
    for (const { command } of uiText.welcome.examples) {
        expect(log.getByText(command, { selector: 'code' })).toBeTruthy();
    }
    expect(log.queryByText(uiText.welcome.help)).toBeNull();

    await screen.findByLabelText(uiText.playerName);
    fireEvent.change(screen.getByLabelText(uiText.playerName), { target: { value: 'Ari' } });
    const start = screen.getByRole<HTMLButtonElement>('button', { name: uiText.startGame });
    await vi.waitFor(() => expect(start.disabled).toBe(false));
    fireEvent.click(start);

    expect(await log.findByRole('heading', { name: views.start.location.name })).toBeTruthy();
    expect(logElement.firstElementChild?.textContent).toBe(uiText.welcome.help);
    expect(log.queryByText(uiText.welcome.title)).toBeNull();
    expect(screen.getByLabelText(uiText.command)).toBeTruthy();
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
    const log = within(screen.getByRole('log'));

    await screen.findByLabelText(uiText.playerName);
    const start = screen.getByRole<HTMLButtonElement>('button', { name: uiText.signIn.guest });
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
    expect(log.getByRole('heading', { name: uiText.welcome.title })).toBeTruthy();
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
    expect(await log.findByRole('heading', { name: views.corridor.location.name })).toBeTruthy();
    expect(gameRequest.mock.calls[1]?.[1]?.headers).toMatchObject({ Authorization: 'Bearer second-session' });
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
    fireEvent.click(await screen.findByRole('button', { name: uiText.signIn.schoolMode }));
    expect(screen.queryByLabelText(uiText.playerName)).toBeNull();
    fireEvent.change(screen.getByLabelText(uiText.signIn.username), { target: { value: 'student' } });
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
