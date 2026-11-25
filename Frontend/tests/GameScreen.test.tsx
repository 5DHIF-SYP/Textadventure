// @vitest-environment jsdom

import { cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { GameScreen } from '../src/components/GameScreen';
import { uiText } from '../src/components/uiText';

afterEach(cleanup);

describe('GameScreen command form (E13-01)', () => {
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
});
