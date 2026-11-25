// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { GameScreen } from '../src/components/GameScreen';
import { uiText } from '../src/components/uiText';
import { helpText } from '../src/content/help.en';

afterEach(cleanup);

it.each([
    { fixtureMode: false, guide: helpText.guide },
    { fixtureMode: true, guide: helpText.demo },
])('offers local game help while commands are unavailable (E13-11)', ({ fixtureMode, guide }) => {
    const onCommand = vi.fn();
    render(<GameScreen entries={[]} phase="offline" fixtureMode={fixtureMode} onCommand={onCommand} onRetry={vi.fn()} />);

    const summary = screen.getByText(uiText.offlineHelp);
    const details = summary.closest('details');
    if (!details) throw new Error('Expected a help disclosure.');
    expect(details.open).toBe(false);

    fireEvent.click(summary);

    expect(details.open).toBe(true);
    expect(within(details).getByText(/Type a command/).textContent).toBe(guide);
    expect(screen.getByRole<HTMLInputElement>('textbox', { name: uiText.command }).readOnly).toBe(true);
    expect(onCommand).not.toHaveBeenCalled();
});

it('returns keyboard focus to the command field when retry starts (E13-01)', () => {
    const onRetry = vi.fn();
    const props = { entries: [], fixtureMode: false, onCommand: vi.fn(), onRetry };
    const { rerender } = render(<GameScreen {...props} phase="offline" />);
    const retry = screen.getByRole('button', { name: uiText.retry });
    retry.focus();

    fireEvent.click(retry);
    rerender(<GameScreen {...props} phase="loading" />);

    const input = screen.getByRole<HTMLInputElement>('textbox', { name: uiText.command });
    expect(onRetry).toHaveBeenCalledOnce();
    expect(screen.queryByRole('button', { name: uiText.retry })).toBeNull();
    expect(document.activeElement).toBe(input);
    expect(input.readOnly).toBe(true);

    rerender(<GameScreen {...props} phase="ready" />);
    expect(document.activeElement).toBe(input);
    expect(input.readOnly).toBe(false);
});
