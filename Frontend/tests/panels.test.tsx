// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { GameScreen } from '../src/components/GameScreen';
import type { HistoryEntry } from '../src/game/useGame';
import { uiText } from '../src/content/en';

afterEach(() => { cleanup(); vi.useRealTimers(); });

it('shows the destination after go north without a previous look (E02-05, E13-05)', () => {
    const start = { location: { name: 'Main Hall', description: 'Entrance' } };
    const destination = { location: { name: 'Hallway EG', description: 'A quiet corridor.' },
        directions: { south: 'Main Hall' }, objects: [{ name: 'Noticeboard' }] };
    const entries: HistoryEntry[] = [
        { id: 1, kind: 'welcome', text: '' },
        { id: 2, kind: 'view', view: start },
        { id: 3, kind: 'command', text: 'go north', snapshot: start },
        { id: 4, kind: 'reply', reply: { message: 'You walk north.' } },
        { id: 5, kind: 'view', view: destination },
    ];
    render(<GameScreen entries={entries} view={destination} session={{ playerName: 'Test', guest: true }}
        phase="ready" fixtureMode={false} onCommand={() => true} onRetry={() => undefined} />);
    const log = within(screen.getByRole('log'));
    expect(log.getByRole('heading', { name: 'Hallway EG' })).toBeTruthy();
    for (const text of ['You walk north.', 'A quiet corridor.', 'South', 'Main Hall', 'Noticeboard']) {
        expect(log.getByText(text)).toBeTruthy();
    }
    fireEvent.click(screen.getByRole('button', { name: uiText.previousPage }));
    expect(log.getByText(uiText.welcome.title)).toBeTruthy();
    expect(log.queryByText('Main Hall')).toBeNull();
});

it.each(['north', 'nwuidajowidowia', 'help', 'debug'])(
    'opens all guest panels on first command %s and preserves them after rejection (E13-05)',
    (command) => {
        const hall = { location: { name: 'Hall', description: 'Entrance' },
            players: [{ name: 'GU' }], npcs: [{ name: 'Teacher' }], interactions: ['pet Cat'] };
        const welcome: HistoryEntry[] = [
            { id: 1, kind: 'welcome', text: '' },
            { id: 2, kind: 'view', view: hall },
        ];
        const props = { session: { guest: true, playerName: 'Test' }, phase: 'ready' as const,
            fixtureMode: false, onCommand: () => true, onRetry: () => undefined };
        const { rerender } = render(<GameScreen {...props} view={hall} entries={welcome} />);
        expect(screen.queryByRole('complementary')).toBeNull();
        fireEvent.change(screen.getByLabelText(uiText.command), { target: { value: command } });
        fireEvent.click(screen.getByRole('button', { name: uiText.send }));
        const room = command === 'north' ? { location: { name: 'Lab', description: 'Upstairs' },
            players: [{ name: 'Sam' }], npcs: [{ name: 'Ada' }], interactions: ['open door'] } : hall;
        const entries: HistoryEntry[] = [...welcome];
        if (command !== 'debug') {
            entries.push({ id: 3, kind: 'command', text: command, snapshot: hall });
            if (command === 'north') entries.push({ id: 4, kind: 'view', view: room });
            rerender(<GameScreen {...props} view={room} entries={entries} />);
        }
        const panels = screen.getByRole('complementary');
        const expected = [room.players[0].name, room.npcs[0].name, room.interactions[0]];
        for (const text of expected) expect(within(panels).getByText(text)).toBeTruthy();
        rerender(<GameScreen {...props} view={room} entries={[...entries,
            { id: 5, kind: 'command', text: 'xyz', snapshot: room },
            { id: 6, kind: 'reply', reply: { rejected: true, message: 'Unknown command' }, snapshot: room },
        ]} />);
        expect(screen.getByRole('complementary')).toBe(panels);
        for (const text of expected) expect(within(panels).getByText(text)).toBeTruthy();
    },
);

it('keeps guest welcome clean and synchronizes all panels with pagination (E13-05, E13-07)', () => {
    vi.useFakeTimers();
    const hall = { location: { name: 'Hall', description: 'Entrance' }, objects: [{ name: 'Chalk' }],
        interactions: ['pet Cat'], players: [{ name: 'GU' }], npcs: [{ name: 'Teacher' }] };
    const lab = { location: { name: 'Lab', description: 'Upstairs' },
        interactions: ['open door'], players: [{ name: 'Sam' }], npcs: [{ name: 'Ada' }] };
    const entries: HistoryEntry[] = [
        { id: 1, kind: 'welcome', text: '' },
        { id: 2, kind: 'view', view: hall },
        { id: 3, kind: 'command', text: 'LOOK' },
        { id: 4, kind: 'reply', reply: { message: 'You look around.\nYou can see: Chalk, Teacher.' } },
        { id: 5, kind: 'view', view: hall },
        { id: 6, kind: 'event', eventType: 'message', text: 'GU entered the room.' },
        { id: 7, kind: 'command', text: 'north' },
        { id: 8, kind: 'view', view: lab },
        { id: 9, kind: 'event', eventType: 'message', text: 'Sam arrived.' },
    ];
    render(<GameScreen entries={entries} view={lab} session={{ playerName: 'Test', guest: true }}
        phase="ready" fixtureMode={false} onCommand={() => true} onRetry={() => {}} />);
    const sidebar = () => within(screen.getByRole('complementary'));
    const back = () => fireEvent.click(screen.getByRole('button', { name: uiText.previousPage }));
    for (const name of ['Sam', 'Ada', 'open door']) expect(sidebar().getByText(name)).toBeTruthy();
    back();
    for (const name of ['GU', 'Teacher', 'pet Cat']) expect(sidebar().getByText(name)).toBeTruthy();
    expect(screen.getByText('Sam arrived.')).toBeTruthy();
    expect(sidebar().queryByText('Sam arrived.')).toBeNull();
    act(() => vi.advanceTimersByTime(4000));
    expect(screen.queryByText('Sam arrived.')).toBeNull();
    expect(screen.getByRole('log').textContent).not.toMatch(/Teacher|GU|entered/);
    expect(screen.getByText('You look around.')).toBeTruthy();
    back();
    expect(screen.queryByRole('complementary')).toBeNull();
    expect(screen.queryByText('Hall')).toBeNull();
    expect(screen.getByText(uiText.welcome.title)).toBeTruthy();
    fireEvent.keyDown(screen.getByRole('log'), { key: 'ArrowRight' });
    expect(sidebar().getByText('Teacher')).toBeTruthy();
    fireEvent.keyDown(screen.getByRole('log'), { key: 'ArrowRight' });
    expect(screen.queryByText('Sam arrived.')).toBeNull();
    expect(screen.queryByText('GU entered the room.')).toBeNull();
});
