// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import App from '../src/App';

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
    render(<App />);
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
        finishCommand(new Response('<html>Not Implemented</html>', { status: 501 }));
    });
    expect(await log.findByText('The game cannot process commands yet.')).toBeTruthy();
    expect(screen.getByRole('status').textContent).toBe('');

    expect(input.value).toBe('help');
    fireEvent.click(button);
    expect(await log.findByText(/Help from the game server/)).toBeTruthy();
    expect(request.mock.calls.map(([url]) => url)).toEqual(['/api/game/view', '/api/game/commands', '/api/help']);
    expect(request.mock.calls[1]?.[1]?.body).toBe(JSON.stringify({ text: '  go north  ' }));
});
