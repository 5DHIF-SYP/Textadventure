// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import App from '../src/App';
import { createHttpGameApi } from '../src/api/client';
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
    expect(log.getByText(uiText.welcome.start)).toBeTruthy();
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
