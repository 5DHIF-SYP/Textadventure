// @vitest-environment jsdom

import { act, cleanup, render, screen, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { AsciiAnimation } from '../src/components/AsciiAnimation';
import { GameScreen } from '../src/components/GameScreen';
import { uiText } from '../src/components/uiText';
import type { GameView } from '../src/api/types';

afterEach(cleanup);
afterEach(() => vi.useRealTimers());

const emptyRoom: GameView = {
    location: { name: 'Quiet Hall', description: 'An empty hallway.' },
    directions: { north: 'A door.', east: 'A wall.', south: 'The entrance.', west: 'A window.' },
    gameTime: { day: 1, time: '08:15' },
    objects: [],
    npcs: [],
    interactions: [],
    players: [],
};

function renderRoom(view: GameView) {
    return render(
        <GameScreen
            view={view}
            entries={[{ id: 1, kind: 'view', view }]}
            phase="ready"
            fixtureMode={false}
            onCommand={() => true}
            onRetry={() => undefined}
        />,
    );
}

describe('room display (E02-05, E04-01, E04-04, E13-05)', () => {
    it('renders a location-only backend response without inventing time or directions', () => {
        renderRoom({ location: { name: 'Hall', description: 'Current tile' } });
        const log = within(screen.getByRole('log'));
        expect(log.getByText('Current tile')).toBeTruthy();
        expect(log.getAllByText(uiText.directionUnavailable)).toHaveLength(4);
        expect(screen.queryByText(/Day \d/)).toBeNull();
    });
    it('shows the new tile location and all four directions with empty lists', () => {
        renderRoom(emptyRoom);
        const log = screen.getByRole('log', { name: uiText.history });

        expect(within(log).getByRole('heading', { name: 'Quiet Hall' })).toBeTruthy();
        for (const text of ['A door.', 'A wall.', 'The entrance.', 'A window.', uiText.room.noObjects]) {
            expect(within(log).getByText(text)).toBeTruthy();
        }
        expect(within(log).queryByRole('heading', { name: 'Players' })).toBeNull();
    });

    it('does not claim lists are empty when the current API omits those optional fields', () => {
        const serverView = { ...emptyRoom };
        delete serverView.objects;
        delete serverView.npcs;
        delete serverView.interactions;
        delete serverView.players;
        renderRoom(serverView);
        const log = screen.getByRole('log', { name: uiText.history });

        expect(within(log).queryByText(uiText.room.noObjects)).toBeNull();
        expect(within(log).queryByText(uiText.room.noNpcs)).toBeNull();
    });

    it('shows room objects, people, and interactions with players in the sidebar', () => {
        renderRoom({
            ...emptyRoom,
            objects: [{ name: 'Blackboard', description: 'A large board.', ascii: '[BOARD]' }],
            npcs: [{ name: 'The Teacher', description: 'Waiting by the door.' }],
            interactions: ['Look at the Blackboard', 'Talk to The Teacher'],
            players: [{ name: 'Alex', description: 'Reading the board.' }],
        });
        const log = screen.getByRole('log', { name: uiText.history });

        for (const text of ['Blackboard', /A large board\./, '[BOARD]']) {
            expect(within(log).getByText(text)).toBeTruthy();
        }
        expect(within(log).queryByText(uiText.room.interactions)).toBeNull();
        for (const action of ['Look at the Blackboard', 'Talk to The Teacher']) {
            expect(within(log).queryByText(action)).toBeNull();
            expect(within(screen.getByRole('complementary')).getByText(action)).toBeTruthy();
        }
        expect(within(log).queryByText('The Teacher')).toBeNull();
        expect(within(screen.getByRole('complementary')).getByText('The Teacher')).toBeTruthy();
        expect(within(screen.getByRole('complementary')).getByText('Alex')).toBeTruthy();
        expect(within(log).queryByText('Alex')).toBeNull();
        expect(within(log).queryByRole('heading', { name: 'Players' })).toBeNull();
    });
});

describe('ASCII animation framework (E13-10)', () => {
    it('advances through frames and shows a safe fallback for unknown animations', () => {
        vi.useFakeTimers();
        const { rerender } = render(<AsciiAnimation name="door_open" />);
        expect(screen.getByLabelText('door_open animation').textContent).toContain('[]');

        act(() => vi.advanceTimersByTime(450));
        expect(screen.getByLabelText('door_open animation').textContent).toContain('/');

        rerender(<AsciiAnimation name="unrecognized" />);
        expect(screen.getByLabelText('unrecognized animation').textContent).toBe('[unrecognized]');
    });
});
