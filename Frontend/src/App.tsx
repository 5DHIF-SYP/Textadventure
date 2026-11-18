
import {GameScreen} from "./components/GameScreen.tsx";
import {useLocalFixtures} from "./api/gameApi.ts";
import {useGame} from "./game/useGame.ts";


function App() {


    const { view, entries, phase, submit, loadView } = useGame();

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

export default App
