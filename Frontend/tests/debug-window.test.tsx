// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import App from '../src/App';
import { createHttpGameApi } from '../src/api/client';
import { createPlayerSessionApi } from '../src/api/session';
import views from '../src/mocks/views.json';

afterEach(cleanup);

function toggleDebug() {
    fireEvent.keyDown(window, { code: 'KeyD', altKey: true, shiftKey: true });
}

it('shows a session startup failure before the command input is available (#28)', async () => {
    const request = vi.fn<typeof fetch>().mockResolvedValue(new Response(null, { status: 502 }));
    const sessionApi = createPlayerSessionApi(request, window.sessionStorage);
    render(<App sessionApi={sessionApi} />);
    const input = await screen.findByLabelText('Player name');
    toggleDebug();
    const panel = within(screen.getByRole('region', { name: 'Runtime diagnostics' }));

    fireEvent.change(input, { target: { value: 'Ari' } });
    fireEvent.submit(input.closest('form')!);

    expect(await panel.findByText(/Start session · Failed · HTTP 502/)).toBeTruthy();
    expect(screen.queryByLabelText('Command')).toBeNull();
});

it('toggles diagnostics at runtime without interrupting commands (#28)', async () => {
    let finishCommand!: (response: Response) => void;
    const pending = new Promise<Response>((resolve) => { finishCommand = resolve; });
    const request = vi.fn<typeof fetch>()
        .mockResolvedValueOnce(Response.json(views.start))
        .mockResolvedValueOnce(Response.json({
            status: 'rejected', code: 'MOVE_BLOCKED', message: 'A locked door blocks your way.',
        }))
        .mockReturnValueOnce(pending);
    const api = createHttpGameApi(request);
    render(<App resolveApi={async () => api} />);
    const log = within(screen.getByRole('log'));
    await log.findByText(views.start.location.name);
    expect(screen.queryByRole('region', { name: 'Runtime diagnostics' })).toBeNull();

    fireEvent.change(screen.getByLabelText('Command'), { target: { value: 'debug' } });
    fireEvent.click(screen.getByRole('button', { name: 'Send' }));
    const panel = within(screen.getByRole('region', { name: 'Runtime diagnostics' }));
    expect(panel.getByText('Ready')).toBeTruthy();
    expect(panel.getByText(views.start.location.name)).toBeTruthy();

    fireEvent.change(screen.getByLabelText('Command'), { target: { value: 'go east' } });
    fireEvent.click(screen.getByRole('button', { name: 'Send' }));
    expect(await panel.findByText('MOVE_BLOCKED')).toBeTruthy();
    expect(panel.getByText('A locked door blocks your way.')).toBeTruthy();
    expect(panel.getByText('Active · Send command · Rejected')).toBeTruthy();

    fireEvent.change(screen.getByLabelText('Command'), { target: { value: 'go north' } });
    fireEvent.click(screen.getByRole('button', { name: 'Send' }));
    expect(panel.getByText('Processing command')).toBeTruthy();
    toggleDebug();
    expect(screen.queryByRole('region', { name: 'Runtime diagnostics' })).toBeNull();
    toggleDebug();

    await act(async () => finishCommand(Response.json({
        status: 'ok', message: 'You walk north.', view: views.corridor,
    })));
    const reopened = within(screen.getByRole('region', { name: 'Runtime diagnostics' }));
    expect(reopened.getByText('Ready')).toBeTruthy();
    expect(reopened.getByText(views.corridor.location.name)).toBeTruthy();
    expect(log.getByText('You walk north.')).toBeTruthy();
    expect(reopened.getByText('Resolved · Send command · Rejected')).toBeTruthy();
    expect(request).toHaveBeenCalledTimes(3);
});

it('shows HTTP diagnostics from a failed game view and leaves retry available (#28, NFR-10)', async () => {
    const request = vi.fn<typeof fetch>()
        .mockResolvedValueOnce(new Response('private response body', { status: 502 }))
        .mockResolvedValueOnce(Response.json(views.start));
    const api = createHttpGameApi(request);
    render(<App resolveApi={async () => api} />);
    const retry = await screen.findByRole('button', { name: 'Reload game view' });
    expect(screen.queryByText(/HTTP 502/)).toBeNull();

    toggleDebug();
    const panel = within(screen.getByRole('region', { name: 'Runtime diagnostics' }));
    expect(panel.getByText(/Load game view · Failed · HTTP 502/)).toBeTruthy();
    expect(panel.queryByText('private response body')).toBeNull();
    expect(panel.getByText('Offline')).toBeTruthy();

    fireEvent.click(retry);
    expect(await panel.findByText('Ready')).toBeTruthy();
    expect(panel.getByText(views.start.location.name)).toBeTruthy();
});
