// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, expect, it, vi } from 'vitest';
import { AdminPanel } from '../src/components/AdminPanel';
import { GameScreen } from '../src/components/GameScreen';
import { uiText } from '../src/components/uiText';

afterEach(() => {
    cleanup();
    window.sessionStorage.clear();
    vi.unstubAllGlobals();
});

it('shows administration controls only for an admin session', () => {
    const props = {
        entries: [], phase: 'ready' as const, fixtureMode: false,
        onCommand: () => false, onLogout: vi.fn(), onRetry: vi.fn(),
    };
    const { rerender } = render(<GameScreen {...props} session={{ playerName: 'Player', guest: true }} />);
    expect(screen.queryByText(uiText.admin.title)).toBeNull();
    rerender(<GameScreen {...props} session={{ playerName: 'Player', admin: true }} />);
    expect(screen.getByText(uiText.admin.title)).toBeTruthy();
});

it('reloads with the bearer token and requires typed confirmation for a reset', async () => {
    window.sessionStorage.setItem('textadventure-player-session-token', 'test-admin-token');
    const fetch = vi.fn().mockImplementation(async () => new Response(null, { status: 204 }));
    vi.stubGlobal('fetch', fetch);
    const onReload = vi.fn();
    const onReset = vi.fn();
    const text = uiText.admin;
    render(<AdminPanel onReload={onReload} onReset={onReset} />);
    fireEvent.click(screen.getByText(text.title));
    fireEvent.click(screen.getByRole('button', { name: text.reload }));
    await screen.findByText(text.reloaded);
    expect(onReload).toHaveBeenCalledOnce();
    expect(fetch).toHaveBeenCalledWith('/api/admin/world/reload', expect.objectContaining({
        method: 'POST',
        headers: expect.objectContaining({ Authorization: 'Bearer test-admin-token' }),
    }));

    fireEvent.click(screen.getByRole('button', { name: text.reset }));
    const confirmButton = screen.getByRole<HTMLButtonElement>('button', { name: text.confirmReset });
    expect(confirmButton.disabled).toBe(true);
    expect(fetch).toHaveBeenCalledTimes(1);
    fireEvent.change(screen.getByLabelText(text.confirm), { target: { value: 'RESET' } });
    fireEvent.click(confirmButton);
    await vi.waitFor(() => expect(onReset).toHaveBeenCalledOnce());
    expect(fetch).toHaveBeenLastCalledWith('/api/admin/world/reset', expect.objectContaining({
        method: 'POST',
        body: JSON.stringify({ confirmation: 'RESET' }),
    }));
});
