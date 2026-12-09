package at.htl.textadventure.application;

import at.htl.textadventure.application.game.GameBoundaryException;
import at.htl.textadventure.application.game.GameRuntime;
import at.htl.textadventure.application.game.GameView;
import at.htl.textadventure.application.game.GameViewProjector;
import at.htl.textadventure.domain.player.PlayerIdentity;
import at.htl.textadventure.persistence.PlayerStateRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import static at.htl.textadventure.application.game.GameBoundaryException.Reason.*;

@Service
public class GameViewService {
    private final PlayerStateRepository players;
    private final ObjectProvider<GameRuntime> runtimes;
    private final GameViewProjector views;

    public GameViewService(PlayerStateRepository players, ObjectProvider<GameRuntime> runtimes, GameViewProjector views) {
        this.players = players;
        this.runtimes = runtimes;
        this.views = views;
    }

    /** Reads only; never spawns a player or initializes a world on GET. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public GameView view(PlayerIdentity identity) {
        try {
            var player = players.findById(identity.id())
                    .orElseThrow(() -> new GameBoundaryException(PLAYER_NOT_READY));
            GameRuntime runtime = runtimes.getIfAvailable();
            if (runtime == null) {
                return views.location(player.worldKey(), player.currentTileKey());
            }
            var state = runtime.load(player);
            if (!state.player().tileKey().equals(player.currentTileKey())) {
                throw new GameBoundaryException(WORLD_UNAVAILABLE);
            }
            var view = runtime.engineFor(player.worldKey()).view(state)
                    .orElseThrow(() -> new GameBoundaryException(WORLD_UNAVAILABLE));
            return runtime.enrich(views.fromEngine(player.worldKey(), player.currentTileKey(), view), player, state);
        } catch (RuntimeException failure) {
            throw GameBoundaryException.from(failure);
        }
    }
}
