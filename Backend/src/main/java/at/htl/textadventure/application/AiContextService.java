package at.htl.textadventure.application;

import at.htl.textadventure.ai.InterpretationContext;
import at.htl.textadventure.application.game.*;
import at.htl.textadventure.domain.player.PlayerIdentity;
import at.htl.textadventure.persistence.PlayerStateRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;
import java.util.Optional;

/** Captures only visible data in a short read-only transaction, before contacting the provider. */
@Service
public class AiContextService {
    public record Snapshot(String worldKey, long playerVersion, InterpretationContext context) { }
    private final PlayerStateRepository players;
    public AiContextService(PlayerStateRepository players) { this.players=players; }

    @Transactional(readOnly=true, isolation=Isolation.REPEATABLE_READ)
    public Optional<Snapshot> capture(PlayerIdentity identity,GameRuntime runtime) {
        var player=players.findById(identity.id()).orElseThrow(() ->
                new GameBoundaryException(GameBoundaryException.Reason.PLAYER_NOT_READY));
        var state=runtime.load(player);
        if(!state.player().tileKey().equals(player.currentTileKey()))
            throw new GameBoundaryException(GameBoundaryException.Reason.WORLD_UNAVAILABLE);
        return runtime.interpretationContext(player,state).map(context -> new Snapshot(player.worldKey(),player.version(),context));
    }
}
