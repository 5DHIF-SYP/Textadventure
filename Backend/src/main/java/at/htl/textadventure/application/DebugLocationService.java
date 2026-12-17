package at.htl.textadventure.application;

import at.htl.textadventure.application.game.GameBoundaryException;
import at.htl.textadventure.domain.player.PlayerIdentity;
import at.htl.textadventure.persistence.PlayerStateRepository;
import at.htl.textadventure.persistence.RoomDefinition;
import at.htl.textadventure.persistence.WorldDefinitionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import static at.htl.textadventure.application.game.GameBoundaryException.Reason.PLAYER_NOT_READY;
import static at.htl.textadventure.application.game.GameBoundaryException.Reason.WORLD_UNAVAILABLE;

/** Read-only diagnostics: the authenticated player's own saved tile and its authored coordinates. */
@Service
public class DebugLocationService {
    private final PlayerStateRepository players;
    private final WorldDefinitionRepository definitions;

    public DebugLocationService(PlayerStateRepository players, WorldDefinitionRepository definitions) {
        this.players = players;
        this.definitions = definitions;
    }

    /** Never spawns a player; an unassociated identity is reported as not ready. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public DebugLocation location(PlayerIdentity identity) {
        try {
            var player = players.findById(identity.id())
                    .orElseThrow(() -> new GameBoundaryException(PLAYER_NOT_READY));
            var tile = definitions.findTile(player.worldKey(), player.currentTileKey())
                    .orElseThrow(() -> new GameBoundaryException(WORLD_UNAVAILABLE));
            String roomName = definitions.findRoom(player.worldKey(), tile.roomKey())
                    .map(RoomDefinition::name).orElse(null);
            return new DebugLocation(player.worldKey(), tile.roomKey(), roomName, tile.tileKey(),
                    tile.x(), tile.y(), tile.z());
        } catch (RuntimeException failure) {
            throw GameBoundaryException.from(failure);
        }
    }

    public record DebugLocation(String worldKey, String roomKey, String roomName, String tileKey,
                                int x, int y, int z) {
    }
}
