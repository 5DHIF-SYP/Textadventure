// @vitest-environment jsdom
import { fireEvent, render, screen } from '@testing-library/react';
import { expect, it, vi } from 'vitest';
import { GameScreen } from '../src/components/GameScreen';
import { uiText } from '../src/components/uiText';

it('asks for a player name before showing the game command input (E10-05)', async () => {
    const onStartSession = vi.fn<(name: string) => Promise<boolean>>().mockResolvedValue(true);
    render(
        <GameScreen
            entries={[]}
            phase="ready"
            fixtureMode={false}
            session={null}
            sessionRequired
            connected={false}
            onStartSession={onStartSession}
            onCommand={() => false}
            onRetry={() => undefined}
        />,
    );

    expect(screen.queryByLabelText(uiText.command)).toBeNull();
    fireEvent.change(screen.getByLabelText(uiText.playerName), { target: { value: 'Ari' } });
    fireEvent.click(screen.getByRole('button', { name: uiText.startGame }));

    expect(onStartSession).toHaveBeenCalledExactlyOnceWith('Ari');
});
