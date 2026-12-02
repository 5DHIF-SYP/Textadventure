// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import App from '../src/App';
import { createHttpGameApi } from '../src/api/client';
import type { CommandDetails } from '../src/api/types';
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

it('keeps the console usable with the backend scaffold (E01-01, E13-11, E13-12)', async () => {
    let finishCommand!: (response: Response) => void;
    const commandResponse = new Promise<Response>((resolve) => { finishCommand = resolve; });
    const request = vi.fn<typeof fetch>()
        .mockResolvedValueOnce(new Response(null, { status: 404 }))
        .mockReturnValueOnce(commandResponse)
        .mockResolvedValueOnce(Response.json({ message: 'Help from the game server.' }));
    vi.stubGlobal('fetch', request);
    render(<App sessionApi={signedInSession} />);
    const log = within(screen.getByRole('log'));
    await log.findByText('The game world is currently unavailable.');

    const input = screen.getByLabelText<HTMLInputElement>('Command');
    const button = screen.getByRole<HTMLButtonElement>('button', { name: 'Send' });
    fireEvent.change(input, { target: { value: '  go north  ' } });
    fireEvent.click(button);

    expect(screen.getByRole('status').textContent).toBe('Processing command…');
    expect(button.disabled).toBe(true);
    fireEvent.change(input, { target: { value: 'help' } });
    fireEvent.submit(input.form!);

    await act(async () => {
        finishCommand(Response.json({
            status: 'rejected',
            code: 'COMMANDS_UNAVAILABLE',
            message: 'Commands cannot be executed yet. The game engine is not connected.',
        }, { status: 501 }));
    });
    expect(await log.findByText('The game cannot process commands yet.')).toBeTruthy();
    expect(screen.getByRole('status').textContent).toBe('');

    expect(input.value).toBe('help');
    fireEvent.click(button);
    expect(await log.findByText(/Help from the game server/)).toBeTruthy();
    expect(request.mock.calls.map(([url]) => url)).toEqual(['/api/game/view', '/api/game/commands', '/api/help']);
    expect(request.mock.calls[1]?.[1]?.body).toBe(JSON.stringify({ text: '  go north  ' }));
});

it.each(['inventory', 'Could you open my backpack?'])('sends "%s" verbatim and shows the returned inventory (E10-05, E13-06)', async (command) => {
    const message = 'The backpack buckle clicks.\nYou unfold the pouch.';
    const request = vi.fn<typeof fetch>()
        .mockResolvedValueOnce(Response.json(views.start))
        .mockResolvedValueOnce(Response.json({
            status: 'ok',
            message,
            view: views.start,
            inventory: {
                items: [{ key: 'flashlight', name: 'Flashlight', amount: 1, weightKg: 1 }],
                weightKg: 1,
                capacityKg: 20,
            },
        }));
    const getSessionToken = vi.fn<() => string>()
        .mockReturnValueOnce('session-at-start')
        .mockReturnValueOnce('updated-session-for-command');
    const api = createHttpGameApi(request, getSessionToken);
    render(<App resolveApi={async () => api} />);
    const log = within(screen.getByRole('log'));
    await log.findByText(views.start.location.name);
    expect(log.queryByText(/Weight:/)).toBeNull();
    expect(log.queryByText(/Flashlight/)).toBeNull();

    fireEvent.change(screen.getByLabelText('Command'), { target: { value: command } });
    fireEvent.click(screen.getByRole('button', { name: 'Send' }));

    const inventory = await log.findByText(/Flashlight/);
    expect(inventory.tagName).toBe('PRE');
    expect(inventory.textContent).toContain('Flashlight × 1');
    expect(inventory.textContent).toContain('Weight: 1 / 20 kg');
    expect(log.getByText(/The backpack buckle clicks/).textContent).toBe(message);
    expect(log.getAllByText(views.start.location.name)).toHaveLength(1);
    expect(request.mock.calls[1]?.[1]?.body).toBe(JSON.stringify({ text: command }));
    expect(request.mock.calls.map(([url, options]) => [url, options?.headers])).toEqual([
        ['/api/game/view', { Accept: 'application/json', Authorization: 'Bearer session-at-start' }],
        ['/api/game/commands', {
            Accept: 'application/json', Authorization: 'Bearer updated-session-for-command', 'Content-Type': 'application/json',
        }],
    ]);
});

it.each([
    { description: 'text alone', inventory: undefined },
    {
        description: 'text with inventory',
        inventory: {
            items: [{ key: 'chalk', name: 'Chalk', amount: 2, weightKg: 0.25 }],
            weightKg: 0.5,
            capacityKg: 20,
        },
    },
])('renders a backpack reply with $description (E05-02, E13-06)', async ({ inventory }) => {
    const command = 'open my backpack';
    const message = 'You open your backpack.';
    const request = vi.fn<typeof fetch>()
        .mockResolvedValueOnce(Response.json(views.start))
        .mockResolvedValueOnce(Response.json({ status: 'ok', message, view: views.start, inventory }));
    const api = createHttpGameApi(request);
    render(<App resolveApi={async () => api} />);
    const log = within(screen.getByRole('log'));
    await log.findByText(views.start.location.name);

    fireEvent.change(screen.getByLabelText('Command'), { target: { value: command } });
    fireEvent.click(screen.getByRole('button', { name: 'Send' }));

    expect(await log.findByText(message)).toBeTruthy();
    if (inventory) {
        const frame = log.getByText(/Weight: 0\.5 \/ 20 kg/);
        expect(frame.tagName).toBe('PRE');
        expect(frame.textContent).toContain('Chalk × 2');
    } else {
        expect(log.queryByText(/Weight:/)).toBeNull();
    }
});

it.each([
    ['The toolbox is too heavy.', 'The toolbox is too heavy.'],
    ['', 'You cannot carry this item. It exceeds your weight limit.'],
])('shows the engine weight rejection in the console (E05-04): %s', async (message, expected) => {
    const request = vi.fn<typeof fetch>()
        .mockResolvedValueOnce(Response.json(views.start))
        .mockResolvedValueOnce(Response.json({ status: 'rejected', code: 'TOO_HEAVY', message }));
    const api = createHttpGameApi(request);
    render(<App resolveApi={async () => api} />);
    const log = within(screen.getByRole('log'));
    await log.findByText(views.start.location.name);

    fireEvent.change(screen.getByLabelText('Command'), { target: { value: 'take toolbox' } });
    fireEvent.click(screen.getByRole('button', { name: 'Send' }));

    expect((await log.findByText(expected)).classList.contains('error')).toBe(true);
    expect(log.queryByText(/Weight:/)).toBeNull();
    expect(screen.getByRole<HTMLInputElement>('textbox', { name: 'Command' }).readOnly).toBe(false);
});

it.each<{ command: string; result: CommandDetails; output: RegExp }>([
    {
        command: 'show quests',
        result: { kind: 'active-quests', quests: [{ title: 'Find the chalk', objectives: ['Check the office'] }] },
        output: /Active quests.*Find the chalk.*Check the office/,
    },
    {
        command: 'time',
        result: { kind: 'game-time', gameTime: { date: '2026-12-03', time: '07:04' } },
        output: /Game time: 2026-12-03, 07:04/,
    },
])('displays the structured reply to $command in the shared console (E08-06, E09-06)', async ({
    command, result, output,
}) => {
    const request = vi.fn<typeof fetch>()
        .mockResolvedValueOnce(Response.json(views.start))
        .mockResolvedValueOnce(Response.json({ status: 'ok', message: '', view: views.start, result }));
    const api = createHttpGameApi(request);
    render(<App resolveApi={async () => api} />);
    const log = within(screen.getByRole('log'));
    await log.findByText(views.start.location.name);

    fireEvent.change(screen.getByLabelText('Command'), { target: { value: command } });
    fireEvent.click(screen.getByRole('button', { name: 'Send' }));

    expect(await log.findByText(output)).toBeTruthy();
    expect(log.getAllByText(views.start.location.name)).toHaveLength(1);
});
