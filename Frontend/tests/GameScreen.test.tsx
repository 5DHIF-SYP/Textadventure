// @vitest-environment jsdom
/// <reference types="node" />

import { cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { maxCommandLength } from '../src/api/types';
import { GameScreen } from '../src/components/GameScreen';
import { readFileSync } from 'node:fs';
import { uiText } from '../src/components/uiText';
import type { HistoryEntry } from '../src/game/useGame';

afterEach(cleanup);

it('leaves one character between the clock and live indicator (E13-08)', () => {
    render(<GameScreen entries={[]} phase="ready" fixtureMode={false} connected
        view={{ location: { name: 'Hall', description: '' }, gameTime: { day: 521, time: '00:49' } }}
        session={{ playerName: 'Test' }} onCommand={() => true} onRetry={vi.fn()} />);
    const style = document.createElement('style');
    style.textContent = readFileSync('src/components/GameScreen.css', 'utf8');
    document.head.append(style);
    try {
        const clock = screen.getByText('Day 521 · 00:49');
        expect(clock.nextElementSibling?.textContent).toBe(uiText.liveConnected);
        expect(getComputedStyle(clock.parentElement!).columnGap).toBe('1ch');
        expect(getComputedStyle(clock.firstElementChild!).width).toBe('1rem');
    } finally {
        style.remove();
    }
});

it('shows the full player name on one line without an ellipsis (E13-01)', () => {
    const playerName = 'Alexandra Maria Mustermann';
    render(<GameScreen entries={[]} phase="ready" fixtureMode={false} session={{ playerName }}
        onCommand={() => true} onRetry={vi.fn()} onLogout={vi.fn()} />);
    const label = screen.getByTitle(playerName);
    expect(label.textContent).toBe(playerName);
    const style = document.createElement('style');
    style.textContent = readFileSync('src/components/GameScreen.css', 'utf8');
    document.head.append(style);
    try {
        const css = getComputedStyle(label);
        expect(css.whiteSpace).toBe('nowrap');
        expect(css.textOverflow).not.toBe('ellipsis');
        expect(css.overflow).toBe('clip');
        expect(css.overflowX).not.toMatch(/auto|scroll/);
    } finally {
        style.remove();
    }
    expect(screen.getByRole('button', { name: uiText.logout })).toBeTruthy();
});

it('fits long names beside Logout and restores normal size when space returns', () => {
    let resize!: () => void;
    vi.stubGlobal('ResizeObserver', class {
        constructor(callback: () => void) { resize = callback; }
        observe() {}
        disconnect() {}
    });
    try {
        const playerName = 'Alexandra Maria Mustermann';
        render(<GameScreen entries={[]} phase="ready" fixtureMode={false} session={{ playerName }}
            onCommand={() => true} onRetry={vi.fn()} onLogout={vi.fn()} />);
        const slot = screen.getByTitle(playerName);
        const text = screen.getByText(playerName);
        let width = 180;
        Object.defineProperty(slot, 'clientWidth', { get: () => width });
        Object.defineProperty(text, 'offsetWidth', { value: 240 });
        resize();
        expect(text.style.transform).toBe('scale(0.75)');
        width = 300;
        resize();
        expect(text.style.transform).toBe('none');
    } finally {
        vi.unstubAllGlobals();
    }
});

describe('GameScreen command form (E13-01)', () => {
    it('accepts a composed command only after the input method commits the text', () => {
        const onCommand = vi.fn<(text: string) => boolean>().mockReturnValue(true);
        render(
            <GameScreen
                entries={[{ id: 1, kind: 'command', text: 'look' }]}
                phase="ready"
                fixtureMode={false}
                onCommand={onCommand}
                onRetry={vi.fn()}
            />,
        );
        const input = screen.getByRole<HTMLInputElement>('textbox', { name: uiText.command });
        const send = screen.getByRole<HTMLButtonElement>('button', { name: uiText.send });

        fireEvent.compositionStart(input);
        fireEvent.change(input, { target: { value: 'go to 東京' } });
        expect(fireEvent.keyDown(input, { key: 'ArrowUp' })).toBe(true);
        expect(fireEvent.keyDown(input, { key: 'Enter', isComposing: true })).toBe(true);
        expect(send.disabled).toBe(true);
        fireEvent.submit(input.form!);
        expect(onCommand).not.toHaveBeenCalled();
        expect(input.value).toBe('go to 東京');

        fireEvent.change(input, { target: { value: 'go to 東京駅' } });
        fireEvent.compositionEnd(input, { data: '東京駅' });
        expect(send.disabled).toBe(false);
        fireEvent.submit(input.form!);
        expect(onCommand).toHaveBeenCalledExactlyOnceWith('go to 東京駅');
    });

    it('shows the history and submits a free-text command using the form', () => {
        const onCommand = vi.fn<(text: string) => boolean>().mockReturnValue(true);
        render(
            <GameScreen
                entries={[{ id: 1, kind: 'message', text: 'You look around.' }]}
                phase="ready"
                fixtureMode={false}
                onCommand={onCommand}
                onRetry={vi.fn()}
            />,
        );

        const log = screen.getByRole('log', { name: uiText.history });
        expect(within(log).getByText('You look around.').textContent).toBe('You look around.');

        const input = screen.getByRole<HTMLInputElement>('textbox', { name: uiText.command });
        const send = screen.getByRole<HTMLButtonElement>('button', { name: uiText.send });
        expect(send.disabled).toBe(true);

        fireEvent.change(input, { target: { value: 'Could I look around?' } });
        expect(send.disabled).toBe(false);
        fireEvent.click(send);

        expect(onCommand).toHaveBeenCalledOnce();
        expect(onCommand).toHaveBeenCalledWith('Could I look around?');
        expect(input.value).toBe('');
        expect(document.activeElement).toBe(input);
    });

    it('keeps a draft when the console declines to send it', () => {
        const onCommand = vi.fn<(text: string) => boolean>().mockReturnValue(false);
        render(
            <GameScreen
                entries={[]}
                phase="ready"
                fixtureMode={false}
                onCommand={onCommand}
                onRetry={vi.fn()}
            />,
        );

        const input = screen.getByRole<HTMLInputElement>('textbox', { name: uiText.command });
        fireEvent.change(input, { target: { value: 'look' } });
        fireEvent.click(screen.getByRole('button', { name: uiText.send }));

        expect(onCommand).toHaveBeenCalledOnce();
        expect(input.value).toBe('look');
    });

    it('describes the help command next to the input (E13-11)', () => {
        render(
            <GameScreen
                entries={[]}
                phase="ready"
                fixtureMode={false}
                onCommand={vi.fn()}
                onRetry={vi.fn()}
            />,
        );

        expect(screen.getByRole('textbox', {
            name: uiText.command,
            description: uiText.commandHint,
        })).toBeTruthy();
        expect(screen.getByText(uiText.commandHint)).toBeTruthy();
    });

    it('gives mobile keyboards a Send action without automatic capitalization', () => {
        render(<GameScreen entries={[]} phase="ready" fixtureMode={false} onCommand={vi.fn()} onRetry={vi.fn()} />);

        const input = screen.getByRole('textbox', { name: uiText.command });
        expect(input.getAttribute('enterkeyhint')).toBe('send');
        expect(input.getAttribute('autocapitalize')).toBe('none');
    });

    it.each(['loading', 'offline'] as const)('hides command prompts when the input is locked (%s)', (phase) => {
        render(<GameScreen entries={[]} phase={phase} fixtureMode={false} onCommand={vi.fn()} onRetry={vi.fn()} />);

        const input = screen.getByRole<HTMLInputElement>('textbox', { name: uiText.command });
        expect(input.readOnly).toBe(true);
        expect(input.getAttribute('placeholder')).toBeNull();
        expect(input.getAttribute('aria-describedby')).toBeNull();
        expect(screen.queryByText(uiText.commandHint)).toBeNull();
    });

    it('recalls earlier commands in order and restores the draft with ArrowDown (E13-01)', () => {
        const onCommand = vi.fn<(text: string) => boolean>().mockReturnValue(true);
        render(
            <GameScreen
                entries={[
                    { id: 1, kind: 'command', text: 'look' },
                    { id: 2, kind: 'message', text: 'You look around.' },
                    { id: 3, kind: 'command', text: '  go north  ' },
                ]}
                phase="ready"
                fixtureMode={false}
                onCommand={onCommand}
                onRetry={vi.fn()}
            />,
        );

        const input = screen.getByRole<HTMLInputElement>('textbox', { name: uiText.command });
        fireEvent.change(input, { target: { value: 'Can I open the ' } });
        fireEvent.keyDown(input, { key: 'ArrowUp' });
        expect(input.value).toBe('  go north  ');
        fireEvent.keyDown(input, { key: 'ArrowUp' });
        expect(input.value).toBe('look');
        fireEvent.keyDown(input, { key: 'ArrowUp' });
        expect(input.value).toBe('look');
        fireEvent.keyDown(input, { key: 'ArrowDown' });
        expect(input.value).toBe('  go north  ');
        fireEvent.keyDown(input, { key: 'ArrowDown' });
        expect(input.value).toBe('Can I open the ');
        expect(onCommand).not.toHaveBeenCalled();

        fireEvent.keyDown(input, { key: 'ArrowUp' });
        fireEvent.click(screen.getByRole('button', { name: uiText.send }));
        expect(onCommand).toHaveBeenCalledExactlyOnceWith('  go north  ');
        expect(input.value).toBe('');
    });

    it('treats edits to a recalled command as a new draft', () => {
        render(
            <GameScreen
                entries={[{ id: 1, kind: 'command', text: 'go north' }]}
                phase="ready"
                fixtureMode={false}
                onCommand={vi.fn()}
                onRetry={vi.fn()}
            />,
        );

        const input = screen.getByRole<HTMLInputElement>('textbox', { name: uiText.command });
        fireEvent.keyDown(input, { key: 'ArrowUp' });
        fireEvent.change(input, { target: { value: 'go south' } });
        fireEvent.keyDown(input, { key: 'ArrowUp' });
        expect(input.value).toBe('go north');
        fireEvent.keyDown(input, { key: 'ArrowDown' });
        expect(input.value).toBe('go south');
    });

    it('restores a draft with Escape only during history recall (E13-01)', () => {
        render(
            <GameScreen
                entries={[{ id: 1, kind: 'command', text: 'look' }]}
                phase="ready"
                fixtureMode={false}
                onCommand={vi.fn()}
                onRetry={vi.fn()}
            />,
        );
        const input = screen.getByRole<HTMLInputElement>('textbox', { name: uiText.command });
        fireEvent.change(input, { target: { value: 'my draft' } });
        expect(fireEvent.keyDown(input, { key: 'Escape' })).toBe(true);
        expect(input.value).toBe('my draft');

        fireEvent.keyDown(input, { key: 'ArrowUp' });
        expect(input.value).toBe('look');
        expect(fireEvent.keyDown(input, { key: 'Escape', isComposing: true })).toBe(true);
        expect(input.value).toBe('look');
        expect(fireEvent.keyDown(input, { key: 'Escape' })).toBe(false);
        expect(input.value).toBe('my draft');
    });

    it('locks the form while the game view loads', () => {
        render(
            <GameScreen
                entries={[]}
                phase="loading"
                fixtureMode={false}
                onCommand={vi.fn()}
                onRetry={vi.fn()}
            />,
        );

        const input = screen.getByRole<HTMLInputElement>('textbox', { name: uiText.command });
        const send = screen.getByRole<HTMLButtonElement>('button', { name: uiText.send });
        expect(input.readOnly).toBe(true);
        expect(send.disabled).toBe(true);
        expect(screen.getByRole('status').textContent).toContain(uiText.loading);
    });

    it('retains oversized text, describes the limit beside the field, and sends the corrected draft (NFR-10)', () => {
        const onCommand = vi.fn<(text: string) => boolean>().mockReturnValue(true);
        render(
            <GameScreen
                entries={[]}
                phase="ready"
                fixtureMode={false}
                onCommand={onCommand}
                onRetry={vi.fn()}
            />,
        );
        const input = screen.getByRole<HTMLInputElement>('textbox', { name: uiText.command });
        const send = screen.getByRole<HTMLButtonElement>('button', { name: uiText.send });
        const validDraft = '🎒'.repeat(maxCommandLength / 2);
        const oversizedDraft = validDraft + '!';

        fireEvent.change(input, { target: { value: oversizedDraft } });
        expect(input.value).toBe(oversizedDraft);
        expect(input.getAttribute('aria-invalid')).toBe('true');
        expect(screen.getByRole('textbox', {
            name: uiText.command,
            description: `${uiText.commandHint} ${uiText.tooLong(maxCommandLength)}`,
        })).toBe(input);
        expect(send.disabled).toBe(true);
        fireEvent.submit(input.form!);
        expect(onCommand).not.toHaveBeenCalled();

        fireEvent.change(input, { target: { value: validDraft } });
        expect(input.hasAttribute('aria-invalid')).toBe(false);
        expect(screen.queryByText(uiText.tooLong(maxCommandLength))).toBeNull();
        expect(send.disabled).toBe(false);
        fireEvent.click(send);
        expect(onCommand).toHaveBeenCalledExactlyOnceWith(validDraft);
    });
});

describe('GameScreen terminal paging', () => {
    const entrance = {
        location: { name: 'Entrance', description: 'The starting room.' },
        directions: { north: 'A hall.', east: 'A wall.', south: 'A door.', west: 'A window.' },
        gameTime: { day: 1, time: '08:00' },
    };
    const hall = { ...entrance, location: { name: 'Hall', description: 'A hallway.' } };
    const entries: HistoryEntry[] = [
        { id: 1, kind: 'view', view: entrance },
        { id: 2, kind: 'command', text: 'go north' },
        { id: 3, kind: 'reply', reply: { message: 'You walk north.' } },
        { id: 4, kind: 'view', view: hall },
        { id: 5, kind: 'command', text: 'look' },
        { id: 6, kind: 'reply', reply: { message: 'You look around.' } },
    ];
    const props = { phase: 'ready' as const, fixtureMode: false, view: hall, onCommand: vi.fn(), onRetry: vi.fn() };

    it('shows only the current command context instead of the full transcript', () => {
        render(<GameScreen {...props} entries={entries} />);
        const terminal = screen.getByRole('log', { name: uiText.history });

        expect(within(terminal).getByText('look')).toBeTruthy();
        expect(within(terminal).getByText('You look around.')).toBeTruthy();
        expect(within(terminal).getByRole('heading', { name: 'Hall' })).toBeTruthy();
        expect(within(terminal).queryByText('go north')).toBeNull();
        expect(within(terminal).queryByText('You walk north.')).toBeNull();
        expect(screen.getByText('Page 3 of 3')).toBeTruthy();
        expect(screen.getByText(uiText.pageKeyboardHint)).toBeTruthy();
    });

    it('lets the player browse older pages and return to the newest one', () => {
        render(<GameScreen {...props} entries={entries} />);

        fireEvent.click(screen.getByRole('button', { name: uiText.previousPage }));
        const terminal = screen.getByRole('log', { name: uiText.history });
        expect(within(terminal).getByText('go north')).toBeTruthy();
        expect(within(terminal).getByText('You walk north.')).toBeTruthy();
        expect(within(terminal).queryByText('look')).toBeNull();
        expect(screen.getByText('Page 2 of 3')).toBeTruthy();

        fireEvent.click(screen.getByRole('button', { name: uiText.nextPage }));
        expect(within(screen.getByRole('log', { name: uiText.history })).getByText('look')).toBeTruthy();
        expect(screen.getByText('Page 3 of 3')).toBeTruthy();
    });

    it('keeps the selected page when live activity arrives', () => {
        const { rerender } = render(<GameScreen {...props} entries={entries} />);
        fireEvent.click(screen.getByRole('button', { name: uiText.previousPage }));

        const updated = [...entries, { id: 7, kind: 'event' as const, eventType: 'message' as const, text: 'A player joined.' }];
        rerender(<GameScreen {...props} entries={updated} />);

        const terminal = screen.getByRole('log', { name: uiText.history });
        expect(screen.getByText('A player joined.')).toBeTruthy();
        expect(within(terminal).getByText('go north')).toBeTruthy();
        expect(screen.getByText('Page 2 of 3')).toBeTruthy();
        fireEvent.click(screen.getByRole('button', { name: uiText.nextPage }));
        expect(within(screen.getByLabelText(uiText.panels.activity)).getByText('A player joined.')).toBeTruthy();
    });

    it('does not append a full room view to a live message page', () => {
        const eventEntry: HistoryEntry = { id: 1, kind: 'event', eventType: 'message', text: 'probe2 picked up the Chalk' };
        render(<GameScreen {...props} entries={[eventEntry]} />);

        const terminal = screen.getByRole('log', { name: uiText.history });
        expect(within(screen.getByLabelText(uiText.panels.activity)).getByText('probe2 picked up the Chalk')).toBeTruthy();
        expect(within(terminal).queryByRole('heading', { name: 'Hall' })).toBeNull();
    });

    it('keeps a short live message with the existing room view instead of adding another room block', () => {
        const viewEntry: HistoryEntry = { id: 1, kind: 'view', view: hall };
        const eventEntry: HistoryEntry = { id: 2, kind: 'event', eventType: 'message', text: 'Chalk is no longer here.' };
        render(<GameScreen {...props} entries={[viewEntry, eventEntry]} />);
        const terminal = screen.getByRole('log', { name: uiText.history });

        expect(within(terminal).getByRole('heading', { name: 'Hall' })).toBeTruthy();
        expect(within(screen.getByLabelText(uiText.panels.activity)).getByText('Chalk is no longer here.')).toBeTruthy();
        expect(within(terminal).getAllByRole('heading', { name: 'Hall' })).toHaveLength(1);
    });

    it('focuses the history window when clicked so page arrow keys work there', () => {
        render(<GameScreen {...props} entries={entries} />);
        const terminal = screen.getByRole('log', { name: uiText.history });

        fireEvent.click(terminal);
        expect(document.activeElement).toBe(terminal);
        fireEvent.keyDown(terminal, { key: 'ArrowLeft' });

        expect(screen.getByText('Page 2 of 3')).toBeTruthy();
    });

    it.each([
        ['ArrowLeft', 'Page 1 of 3'],
        ['a', 'Page 1 of 3'],
        ['ArrowRight', 'Page 3 of 3'],
        ['b', 'Page 3 of 3'],
    ])('changes pages with %s when focus is outside text fields', (key, expectedPage) => {
        render(<GameScreen {...props} entries={entries} />);

        const terminal = screen.getByRole('log', { name: uiText.history });
        fireEvent.click(screen.getByRole('button', { name: uiText.previousPage }));
        fireEvent.keyDown(terminal, { key });

        expect(screen.getByText(expectedPage)).toBeTruthy();
    });

    it('does not use page shortcuts while the command input is focused', () => {
        render(<GameScreen {...props} entries={entries} />);
        const input = screen.getByRole<HTMLInputElement>('textbox', { name: uiText.command });
        fireEvent.change(input, { target: { value: 'a direction' } });

        fireEvent.keyDown(input, { key: 'a' });
        fireEvent.keyDown(input, { key: 'd' });
        fireEvent.keyDown(input, { key: 'ArrowLeft' });
        fireEvent.keyDown(input, { key: 'ArrowRight' });

        expect(input.value).toBe('a direction');
        expect(screen.getByText('Page 3 of 3')).toBeTruthy();
    });
});
