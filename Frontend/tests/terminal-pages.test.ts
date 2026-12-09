import { describe, expect, it } from 'vitest';
import type { GameView } from '../src/api/types';
import type { HistoryEntry } from '../src/game/useGame';
import { buildTerminalPages } from '../src/game/terminalPages';

const view: GameView = {
    location: { name: 'Entrance', description: 'The starting room.' },
    directions: { north: 'A hall.', east: 'A wall.', south: 'A door.', west: 'A window.' },
    gameTime: { day: 1, time: '08:00' },
};

describe('terminal pages', () => {
    it('keeps a command, reply, and resulting view in one page', () => {
        const entries: HistoryEntry[] = [
            { id: 1, kind: 'view', view },
            { id: 2, kind: 'command', text: 'go north' },
            { id: 3, kind: 'reply', reply: { message: 'You walk north.' } },
            { id: 4, kind: 'view', view: { ...view, location: { name: 'Hall', description: 'A hallway.' } } },
            { id: 5, kind: 'command', text: 'look' },
            { id: 6, kind: 'reply', reply: { message: 'You look around.' } },
        ];

        expect(buildTerminalPages(entries)).toEqual([
            { id: 1, entries: [entries[0]] },
            { id: 2, entries: entries.slice(1, 4) },
            { id: 5, entries: entries.slice(4) },
        ]);
    });

    it('keeps a live event and its refreshed view together on their own page', () => {
        const entries: HistoryEntry[] = [
            { id: 1, kind: 'view', view },
            { id: 2, kind: 'event', eventType: 'world', text: 'The world has changed.' },
            { id: 3, kind: 'view', view },
        ];

        expect(buildTerminalPages(entries).map((page) => page.entries.map((entry) => entry.kind))).toEqual([
            ['view'],
            ['event', 'view'],
        ]);
    });

    it('puts standalone messages on their own pages', () => {
        const entries: HistoryEntry[] = [
            { id: 1, kind: 'message', text: 'A notice.' },
            { id: 2, kind: 'message', text: 'Another notice.' },
        ];

        expect(buildTerminalPages(entries).map((page) => page.entries)).toEqual(entries.map((entry) => [entry]));
    });
});
