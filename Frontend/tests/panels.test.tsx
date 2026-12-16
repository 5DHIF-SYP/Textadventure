// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, expect, it } from 'vitest';
import { GameScreen } from '../src/components/GameScreen';
import type { HistoryEntry } from '../src/game/useGame';
import { uiText } from '../src/content/en';

afterEach(cleanup);

it('keeps guest welcome clean and synchronizes all panels with pagination (E13-05, E13-07)', () => {
    const hall = { location: { name: 'Hall', description: 'Entrance' }, objects: [{ name: 'Chalk' }],
        players: [{ name: 'GU' }], npcs: [{ name: 'Teacher' }] };
    const lab = { location: { name: 'Lab', description: 'Upstairs' },
        players: [{ name: 'Sam' }], npcs: [{ name: 'Ada' }] };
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
    for (const name of ['Sam', 'Ada', 'Sam arrived.']) expect(sidebar().getByText(name)).toBeTruthy();
    back();
    for (const name of ['GU', 'Teacher', 'GU entered the room.']) expect(sidebar().getByText(name)).toBeTruthy();
    expect(screen.queryByText('Sam arrived.')).toBeNull();
    expect(screen.getByRole('log').textContent).not.toMatch(/Teacher|GU|entered/);
    expect(screen.getByText('You look around.')).toBeTruthy();
    back();
    expect(screen.queryByRole('complementary')).toBeNull();
    expect(screen.queryByText('Hall')).toBeNull();
    expect(screen.getByText(uiText.welcome.title)).toBeTruthy();
    fireEvent.keyDown(screen.getByRole('log'), { key: 'ArrowRight' });
    expect(sidebar().getByText('Teacher')).toBeTruthy();
});
