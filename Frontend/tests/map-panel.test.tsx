// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import App from '../src/App';
import { createHttpGameApi } from '../src/api/client';
import type { PlayerSessionApi } from '../src/api/session';
import views from '../src/mocks/views.json';
import { asciiMapFloors, floorForLevel, playerMarker, splitAtPlayer } from '../src/content/map.en';
import { uiText } from '../src/components/uiText';

const signedInSession: PlayerSessionApi = {
    getCurrent: async () => ({ playerName: 'Test player' }),
    create: async (playerName) => ({ playerName }),
};

const atStart = { ...views.start, location: { ...views.start.location, position: { x: 25, y: 21, z: 0 } } };
const inCorridor = { ...views.corridor, location: { ...views.corridor.location, position: { x: 26, y: 20, z: 0 } } };
const upstairs = { ...views.start, location: { name: 'Main Hall OG', description: 'Upper hall.', position: { x: 32, y: 2, z: 1 } } };

afterEach(() => {
    cleanup();
    vi.useRealTimers();
    vi.unstubAllGlobals();
});

/** The diagram with the cell at grid x/y replaced by the marker, computed independently of splitAtPlayer. */
function expectedMarked(diagram: string, x: number, y: number): string {
    const rows = diagram.split('\r\n');
    const header = rows.find((row) => /^ *00 01 02/.test(row))!;
    const column = header.indexOf('00') + x * 3;
    const rowIndex = rows.findIndex((row) => new RegExp(`^ *${y} `).test(row) && row.indexOf(String(y)) < header.indexOf('00'));
    const cells = Array.from(rows[rowIndex]);
    cells[column] = playerMarker;
    rows[rowIndex] = cells.join('');
    return rows.join('\r\n');
}

function mapRegion() {
    return screen.getByRole('region', { name: uiText.mapPanelTitle });
}

function submit(command: string) {
    fireEvent.change(screen.getByLabelText('Command'), { target: { value: command } });
    fireEvent.click(screen.getByRole('button', { name: 'Send' }));
}

// Always-visible map: requested deviation from E13-03 (see README); ASCII presentation per E13-04.
describe('persistent map panel (E13-04)', () => {
    it('is shown immediately without a map command and marks the player position', async () => {
        const request = vi.fn<typeof fetch>().mockResolvedValue(Response.json(atStart));
        vi.stubGlobal('fetch', vi.fn<typeof fetch>().mockResolvedValue(new Response(null, { status: 503 })));
        render(<App resolveApi={async () => createHttpGameApi(request)} sessionApi={signedInSession} />);
        await screen.findByText(atStart.location.name);

        const pre = mapRegion().querySelector('pre')!;
        expect(pre.textContent).toBe(expectedMarked(asciiMapFloors.eg, 25, 21));
        // The start field was the Main Hall "@"; the marker now sits exactly there.
        const rows = asciiMapFloors.eg.split('\r\n');
        const column = rows.find((row) => row.includes('00 01 02'))!.indexOf('25');
        expect(rows.find((row) => row.startsWith(' 21 '))?.[column]).toBe('@');
        expect(within(mapRegion()).getByRole('img', { name: uiText.mapPlayerMarker }).textContent).toBe(playerMarker);
        expect(within(mapRegion()).getByText(uiText.mapPlayerLegend(playerMarker))).toBeTruthy();
        expect(screen.queryByRole('button', { name: /map/i })).toBeNull();
        expect(request.mock.calls.map(([url]) => url)).toEqual(['/api/game/view']);
    });

    it('stays visible in every room and moves the marker with the player, including between floors', async () => {
        const request = vi.fn<typeof fetch>()
            .mockResolvedValueOnce(Response.json(atStart))
            .mockResolvedValueOnce(Response.json({ status: 'ok', message: 'Moved east.', view: inCorridor }))
            .mockResolvedValueOnce(Response.json({ status: 'ok', message: 'Took the stairs.', view: upstairs }));
        vi.stubGlobal('fetch', vi.fn<typeof fetch>().mockRejectedValue(new Error('offline')));
        render(<App resolveApi={async () => createHttpGameApi(request)} sessionApi={signedInSession} />);
        await screen.findByText(atStart.location.name);

        submit('go east');
        await screen.findByText(inCorridor.location.name);
        await waitFor(() => expect(mapRegion().querySelector('pre')?.textContent).toBe(expectedMarked(asciiMapFloors.eg, 26, 20)));
        expect(mapRegion().querySelectorAll('.ta-map-player')).toHaveLength(1);

        submit('go up');
        await screen.findByText(upstairs.location.name);
        await waitFor(() => expect(mapRegion().querySelector('pre')?.textContent).toBe(expectedMarked(asciiMapFloors.og, 32, 2)));
        expect(within(mapRegion()).getByText(uiText.mapFloors.og)).toBeTruthy();
    });

    it('lets the player look at another floor, follow again, and keeps the map on "hide map"', async () => {
        const request = vi.fn<typeof fetch>()
            .mockResolvedValueOnce(Response.json(atStart))
            .mockResolvedValueOnce(Response.json({ status: 'ok', message: 'Took the stairs.', view: upstairs }));
        vi.stubGlobal('fetch', vi.fn<typeof fetch>().mockRejectedValue(new Error('offline')));
        render(<App resolveApi={async () => createHttpGameApi(request)} sessionApi={signedInSession} />);
        await screen.findByText(atStart.location.name);

        submit('map og');
        expect(mapRegion().querySelector('pre')?.textContent).toBe(asciiMapFloors.og);
        expect(within(mapRegion()).getByText(uiText.mapPlayerOtherFloor)).toBeTruthy();
        expect(mapRegion().querySelector('.ta-map-player')).toBeNull();

        submit('map');
        expect(mapRegion().querySelector('pre')?.textContent).toBe(expectedMarked(asciiMapFloors.eg, 25, 21));

        submit('hide map');
        expect(screen.getByText(uiText.mapAlwaysVisible)).toBeTruthy();
        expect(mapRegion()).toBeTruthy();

        // A manual floor choice is dropped once the player changes floors themself.
        submit('map og');
        submit('map eg');
        expect(mapRegion().querySelector('pre')?.textContent).toBe(expectedMarked(asciiMapFloors.eg, 25, 21));
        submit('go up');
        await screen.findByText(upstairs.location.name);
        await waitFor(() => expect(mapRegion().querySelector('pre')?.textContent).toBe(expectedMarked(asciiMapFloors.og, 32, 2)));
        expect(request.mock.calls.map(([url]) => url)).toEqual(['/api/game/view', '/api/game/commands']);
    });

    it('explains when the position is not on any floor map', async () => {
        const bunker = { ...atStart, location: { name: 'Bunker', description: 'Dark.', position: { x: 44, y: 2, z: -1 } } };
        const request = vi.fn<typeof fetch>().mockResolvedValue(Response.json(bunker));
        vi.stubGlobal('fetch', vi.fn<typeof fetch>().mockRejectedValue(new Error('offline')));
        render(<App resolveApi={async () => createHttpGameApi(request)} sessionApi={signedInSession} />);
        await screen.findByText(bunker.location.name);
        expect(within(mapRegion()).getByText(uiText.mapPlayerUnknown)).toBeTruthy();
        expect(mapRegion().querySelector('pre')?.textContent).toBe(asciiMapFloors.eg);
    });

    it('shows the map without a marker for views that carry no position', async () => {
        const request = vi.fn<typeof fetch>().mockResolvedValue(Response.json(views.start));
        vi.stubGlobal('fetch', vi.fn<typeof fetch>().mockRejectedValue(new Error('offline')));
        render(<App resolveApi={async () => createHttpGameApi(request)} sessionApi={signedInSession} />);
        await screen.findByText(views.start.location.name);
        expect(mapRegion().querySelector('pre')?.textContent).toBe(asciiMapFloors.eg);
        expect(mapRegion().querySelector('.ta-map-player')).toBeNull();
    });

    it('refreshes only the visible floor and marks the player on live map content', async () => {
        vi.useFakeTimers();
        const request = vi.fn<typeof fetch>().mockResolvedValueOnce(Response.json(atStart));
        const live = (label: string) => `      00 01\r\n  0   ${label}\r\n 21   @  ·`;
        const mapRequest = vi.fn<typeof fetch>()
            .mockResolvedValueOnce(Response.json({ floor: 'eg', content: live('A') }))
            .mockResolvedValueOnce(Response.json({ floor: 'eg', content: live('B') }))
            .mockResolvedValueOnce(Response.json({ floor: 'og', content: 'Upper floor' }));
        vi.stubGlobal('fetch', mapRequest);
        render(<App resolveApi={async () => createHttpGameApi(request)} sessionApi={signedInSession} />);
        await act(async () => {});
        await act(async () => {});
        // x=25 is outside this two-column live grid, so no marker; the unknown-position note is shown.
        expect(mapRegion().querySelector('pre')?.textContent).toBe(live('A'));
        expect(within(mapRegion()).getByText(uiText.mapPlayerUnknown)).toBeTruthy();
        await act(async () => { await vi.advanceTimersByTimeAsync(2000); });
        expect(mapRegion().querySelector('pre')?.textContent).toBe(live('B'));
        submit('map og');
        await act(async () => {});
        expect(mapRegion().querySelector('pre')?.textContent).toBe('Upper floor');
        expect(mapRequest.mock.calls.map(([url]) => url)).toEqual([
            '/api/game/map?floor=eg', '/api/game/map?floor=eg', '/api/game/map?floor=og',
        ]);
    });

    it('aborts the map request and removes the map when the player signs out', async () => {
        const request = vi.fn<typeof fetch>().mockResolvedValueOnce(Response.json(atStart));
        const mapRequest = vi.fn<typeof fetch>().mockImplementation((_, init) => new Promise<Response>((_, reject) => {
            init?.signal?.addEventListener('abort', () => reject(init.signal?.reason), { once: true });
        }));
        vi.stubGlobal('fetch', mapRequest);
        render(<App resolveApi={async () => createHttpGameApi(request)} sessionApi={{ ...signedInSession, logout: async () => {} }} />);
        await screen.findByText(atStart.location.name);
        const signal = mapRequest.mock.calls[0][1]?.signal;
        expect(signal?.aborted).toBe(false);
        const dialog = document.querySelector('dialog')!;
        dialog.showModal = () => { dialog.open = true; };
        dialog.close = () => { dialog.open = false; };
        fireEvent.click(screen.getByRole('button', { name: uiText.logout }));
        fireEvent.click(within(dialog).getByRole('button', { name: uiText.logout }));
        expect(screen.queryByRole('region', { name: uiText.mapPanelTitle })).toBeNull();
        expect(signal?.aborted).toBe(true);
    });
});

describe('splitAtPlayer', () => {
    // Like the authored map: the wall sits one column left of each three-column field.
    const grid = '      00 01 02\n  0  ┃  │  │  ┃\n 10  ┃  │  │  ┃';

    it('splits at the first character of the x/y cell and keeps everything else', () => {
        const split = splitAtPlayer(grid, 1, 10)!;
        expect(split.before + 'X' + split.after).toBe('      00 01 02\n  0  ┃  │  │  ┃\n 10  ┃  │X │  ┃');
    });

    it('preserves CRLF line endings', () => {
        const crlf = grid.replaceAll('\n', '\r\n');
        const split = splitAtPlayer(crlf, 0, 0)!;
        expect(split.before + 'X' + split.after).toBe('      00 01 02\r\n  0  ┃X │  │  ┃\r\n 10  ┃  │  │  ┃');
    });

    it('pads short rows so tiles beyond the drawing are still marked', () => {
        const split = splitAtPlayer('      00 01 02\n  3', 2, 3)!;
        expect(split.before + 'X' + split.after).toBe('      00 01 02\n  3         X');
    });

    it.each([[3, 0], [0, 5], [-1, 0], [0, -1], [1.5, 0], [Number.NaN, 0], [1000, 0]])
    ('ignores coordinates outside the diagram: x=%s y=%s', (x, y) => {
        expect(splitAtPlayer(grid, x, y)).toBeUndefined();
    });

    it('does not treat the column header as a row and needs a header', () => {
        expect(splitAtPlayer('      00 01 02', 0, 0)).toBeUndefined();
        expect(splitAtPlayer('  0   ┃  ┃', 0, 0)).toBeUndefined();
    });

    it('maps floor levels to diagrams', () => {
        expect(floorForLevel(0)).toBe('eg');
        expect(floorForLevel(1)).toBe('og');
        expect(floorForLevel(-1)).toBeUndefined();
        expect(floorForLevel(undefined)).toBeUndefined();
    });
});
