// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { GameScreen } from '../src/components/GameScreen';

afterEach(cleanup);

it('allows a new draft but prevents another command until the response arrives (E13-01, E13-12)', () => {
    const onCommand = vi.fn<(text: string) => boolean>(() => true);
    const props = { entries: [], fixtureMode: false, onCommand, onRetry: vi.fn() };
    const { rerender } = render(<GameScreen {...props} phase="ready" />);

    const input = screen.getByLabelText<HTMLInputElement>('Command');
    fireEvent.change(input, { target: { value: 'look' } });
    const send = screen.getByRole<HTMLButtonElement>('button', { name: 'Send' });
    fireEvent.click(send);
    expect(onCommand).toHaveBeenCalledExactlyOnceWith('look');

    rerender(<GameScreen {...props} phase="sending" />);
    expect(screen.getByRole('status').textContent).toBe('Processing command…');
    expect(input.readOnly).toBe(false);
    fireEvent.change(input, { target: { value: 'go north' } });
    expect(send.disabled).toBe(true);
    fireEvent.click(send);
    fireEvent.submit(input.form!);
    expect(onCommand).toHaveBeenCalledTimes(1);

    rerender(<GameScreen {...props} phase="ready" />);
    expect(screen.getByRole('status').textContent).toBe('');
    expect(input.value).toBe('go north');
    expect(send.disabled).toBe(false);
    fireEvent.click(send);
    expect(onCommand).toHaveBeenNthCalledWith(2, 'go north');
});

it('replaces the processing indicator with the offline state if recovery fails (E13-12)', () => {
    const props = { entries: [], fixtureMode: false, onCommand: vi.fn(), onRetry: vi.fn() };
    const { rerender } = render(<GameScreen {...props} phase="sending" />);
    const input = screen.getByLabelText<HTMLInputElement>('Command');
    fireEvent.change(input, { target: { value: 'open the door' } });

    rerender(<GameScreen {...props} phase="offline" />);

    expect(screen.queryByText('Processing command…')).toBeNull();
    expect(screen.getByRole('button', { name: 'Reload game view' })).toBeTruthy();
    expect(input.readOnly).toBe(true);
    expect(input.value).toBe('open the door');
});
