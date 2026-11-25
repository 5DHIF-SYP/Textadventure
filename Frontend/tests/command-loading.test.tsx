// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { GameScreen } from '../src/components/GameScreen';

afterEach(cleanup);

it('shows processing and prevents a second command until the response arrives (E13-12)', () => {
    const onCommand = vi.fn<(text: string) => boolean>(() => true);
    const props = { entries: [], fixtureMode: false, onCommand, onRetry: vi.fn() };
    const { rerender } = render(<GameScreen {...props} phase="ready" />);

    fireEvent.change(screen.getByLabelText('Command'), { target: { value: 'look' } });
    const send = screen.getByRole<HTMLButtonElement>('button', { name: 'Send' });
    fireEvent.click(send);
    expect(onCommand).toHaveBeenCalledExactlyOnceWith('look');

    rerender(<GameScreen {...props} phase="sending" />);
    expect(screen.getByRole('status').textContent).toBe('Processing command…');
    expect(screen.getByLabelText<HTMLInputElement>('Command').readOnly).toBe(true);
    expect(send.disabled).toBe(true);
    fireEvent.click(send);
    expect(onCommand).toHaveBeenCalledTimes(1);

    rerender(<GameScreen {...props} phase="ready" />);
    expect(screen.getByRole('status').textContent).toBe('');
    expect(screen.getByLabelText<HTMLInputElement>('Command').readOnly).toBe(false);
});

it('replaces the processing indicator with the offline state if recovery fails (E13-12)', () => {
    const props = { entries: [], fixtureMode: false, onCommand: vi.fn(), onRetry: vi.fn() };
    const { rerender } = render(<GameScreen {...props} phase="sending" />);

    rerender(<GameScreen {...props} phase="offline" />);

    expect(screen.queryByText('Processing command…')).toBeNull();
    expect(screen.getByRole('button', { name: 'Reload game view' })).toBeTruthy();
});
