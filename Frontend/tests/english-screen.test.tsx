// @vitest-environment jsdom

import { cleanup, render, screen, within } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import indexHtml from '../index.html?raw';
import type { GameView } from '../src/api/types';
import { GameScreen } from '../src/components/GameScreen';
import { uiText } from '../src/components/uiText';

afterEach(() => {
    cleanup();
    vi.unstubAllEnvs();
});

it('E13-02 uses the English browser title and language', () => {
    const page = new DOMParser().parseFromString(indexHtml, 'text/html');

    expect(page.documentElement.lang).toBe('en');
    expect(page.title).toBe(uiText.title);
});

it.each([
    ['v0.2.0', 'Version v0.2.0'],
    [undefined, 'Development build'],
    [' ', 'Development build'],
])('E13-02 displays the build identity in the header before a session starts (%s)', (version, label) => {
    vi.stubEnv('VITE_APP_VERSION', version);
    render(
        <GameScreen
            entries={[]}
            phase="loading"
            fixtureMode={false}
            sessionRequired
            onCommand={() => false}
            onRetry={() => undefined}
        />,
    );

    expect(within(screen.getByRole('main')).getByText(label)).toBeTruthy();
});

it('E13-02 renders English controls, directions and the supplied game time', () => {
    const view: GameView = {
        location: { name: 'Entrance Hall', description: 'The school entrance.' },
        directions: { north: 'Corridor', east: 'Door', south: 'Exit', west: 'Noticeboard' },
        gameTime: { day: 12, time: '07:05' },
    };

    render(
        <GameScreen
            entries={[{ id: 1, kind: 'view', view }]}
            view={view}
            phase="ready"
            fixtureMode={false}
            onCommand={() => true}
            onRetry={() => undefined}
        />,
    );

    expect(screen.getByRole('heading', { name: 'Text Adventure' })).toBeTruthy();
    expect(screen.getByRole('textbox', { name: 'Command' })).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Send' })).toBeTruthy();
    expect(screen.getByText('Day 12 · 07:05')).toBeTruthy();

    const history = within(screen.getByRole('log', { name: 'Game history' }));
    expect(history.getByText('North')).toBeTruthy();
    expect(history.getByText('East')).toBeTruthy();
    expect(history.getByText('South')).toBeTruthy();
    expect(history.getByText('West')).toBeTruthy();
    expect(history.getByText('Corridor')).toBeTruthy();
});
