import { GameScreen } from './components/GameScreen';
import { useLocalFixtures } from './api/gameApi';
import type { GameApi } from './api/types';
import { useGame } from './game/useGame';

function App({ resolveApi }: { resolveApi?: () => Promise<GameApi> }) {
    const { view, entries, phase, submit, loadView } = useGame(resolveApi);

    return (
        <GameScreen
            view={view}
            entries={entries}
            phase={phase}
            fixtureMode={useLocalFixtures}
            onCommand={submit}
            onRetry={() => void loadView()}
        />
    );
}

export default App;
