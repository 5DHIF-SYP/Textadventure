import { useCallback } from 'react';
import { GameScreen } from './components/GameScreen';
import { getGameApi, getPlayerSessionsApi, useLocalFixtures } from './api/gameApi';
import type { GameApi } from './api/types';
import type { PlayerSessionApi } from './api/session';
import { useGame } from './game/useGame';

function App({
    resolveApi,
    sessionApi,
}: {
    resolveApi?: () => Promise<GameApi>;
    sessionApi?: PlayerSessionApi;
}) {
    const activeSessionApi = sessionApi ?? (resolveApi ? undefined : getPlayerSessionsApi());
    const { view, entries, phase, submit, loadView, session, sessionRequired, startSession, connected, diagnosticIssue, logout } =
        useGame(resolveApi, activeSessionApi, !resolveApi && !sessionApi);
    const loadDebugLocation = useCallback(async (signal: AbortSignal) => {
        const api = await (resolveApi ?? getGameApi)();
        if (!api.getDebugLocation) throw new Error('Debug location is unavailable.');
        return api.getDebugLocation(signal);
    }, [resolveApi]);

    return (
        <GameScreen
            view={view}
            entries={entries}
            phase={phase}
            fixtureMode={useLocalFixtures}
            session={session}
            sessionRequired={sessionRequired}
            connected={connected}
            diagnosticIssue={diagnosticIssue}
            schoolSignIn={Boolean(activeSessionApi?.signIn)}
            onStartSession={startSession}
            onLogout={logout}
            onCommand={submit}
            onRetry={() => void loadView()}
            onLoadDebugLocation={loadDebugLocation}
        />
    );
}

export default App;
