// @vitest-environment jsdom
import { cleanup, render, screen, within } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { createHttpGameApi } from '../src/api/client';
import type { DebugLocation } from '../src/api/types';
import { DebugWindow } from '../src/components/DebugWindow';

afterEach(cleanup);

const upstairs: DebugLocation = {
    worldKey: 'school', roomKey: 'og14', roomName: 'OG14', tileKey: 'og14-30-1', x: 30, y: 1, z: 1,
};

function renderWindow(props: Partial<Parameters<typeof DebugWindow>[0]> = {}) {
    return render(
        <DebugWindow phase="ready" fixtureMode={false} sessionActive connected entryCount={1}
            location="OG14" {...props} />,
    );
}

it('requests the debug location with the session token and decodes coordinates', async () => {
    const request = vi.fn<typeof fetch>().mockResolvedValue(Response.json(upstairs));
    const api = createHttpGameApi(request, () => 'token-1');

    await expect(api.getDebugLocation!()).resolves.toEqual(upstairs);
    expect(request).toHaveBeenCalledWith('/api/debug/location', expect.objectContaining({
        headers: { Accept: 'application/json', Authorization: 'Bearer token-1' }, cache: 'no-store',
    }));
});

it('rejects a malformed debug location response', async () => {
    const request = vi.fn<typeof fetch>().mockResolvedValue(Response.json({ ...upstairs, z: '1' }));

    await expect(createHttpGameApi(request).getDebugLocation!()).rejects.toThrow('Unexpected game response.');
});

it('surfaces an HTTP failure of the debug location endpoint', async () => {
    const request = vi.fn<typeof fetch>().mockResolvedValue(
        Response.json({ code: 'PLAYER_NOT_READY' }, { status: 409 }));

    await expect(createHttpGameApi(request).getDebugLocation!()).rejects.toMatchObject({ status: 409 });
});

it('shows room, tile and x/y/z under the current location', async () => {
    const loadLocation = vi.fn().mockResolvedValue(upstairs);
    renderWindow({ loadLocation });
    const panel = within(screen.getByRole('region', { name: 'Runtime diagnostics' }));

    expect(await panel.findByText(/Tile og14-30-1 · x 30, y 1, z 1/)).toBeTruthy();
    expect(panel.getByText(/Room OG14 \(og14\)/)).toBeTruthy();
    expect(panel.getByText(/^OG14/)).toBeTruthy();
});

it('shows the room key when the room has no name', async () => {
    renderWindow({ loadLocation: vi.fn().mockResolvedValue({ ...upstairs, roomName: undefined, z: -1 }) });

    expect(await screen.findByText(/Room og14$/)).toBeTruthy();
    expect(screen.getByText(/z -1/)).toBeTruthy();
});

it('reloads the position after a new history entry, also within the same room', async () => {
    const loadLocation = vi.fn()
        .mockResolvedValueOnce(upstairs)
        .mockResolvedValueOnce({ ...upstairs, tileKey: 'og14-31-1', x: 31 });
    const { rerender } = renderWindow({ loadLocation });
    expect(await screen.findByText(/x 30, y 1, z 1/)).toBeTruthy();

    rerender(<DebugWindow phase="ready" fixtureMode={false} sessionActive connected entryCount={2}
        location="OG14" loadLocation={loadLocation} />);

    expect(await screen.findByText(/Tile og14-31-1 · x 31, y 1, z 1/)).toBeTruthy();
    expect(loadLocation).toHaveBeenCalledTimes(2);
});

it('keeps the location row usable when the position cannot be loaded', async () => {
    const loadLocation = vi.fn().mockRejectedValue(new Error('offline'));
    renderWindow({ loadLocation });

    await vi.waitFor(() => expect(loadLocation).toHaveBeenCalledOnce());
    expect(screen.getByText('OG14')).toBeTruthy();
    expect(screen.queryByText(/Tile /)).toBeNull();
});

it('does not request a position without an active session or loader (demo mode)', () => {
    const loadLocation = vi.fn().mockResolvedValue(upstairs);
    renderWindow({ loadLocation, sessionActive: false });
    renderWindow({ loadLocation: undefined, fixtureMode: true });

    expect(loadLocation).not.toHaveBeenCalled();
    expect(screen.queryByText(/Tile /)).toBeNull();
});

it('clears saved coordinates immediately when the session ends', async () => {
    const loadLocation = vi.fn().mockResolvedValue(upstairs);
    const { rerender } = renderWindow({ loadLocation });
    expect(await screen.findByText(/Tile og14/)).toBeTruthy();
    rerender(<DebugWindow phase="ready" fixtureMode={false} sessionActive={false} connected={false}
        entryCount={0} loadLocation={loadLocation} />);
    expect(screen.queryByText(/Tile og14/)).toBeNull();
    expect(loadLocation).toHaveBeenCalledOnce();
});
