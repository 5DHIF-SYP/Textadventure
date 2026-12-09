package at.htl.textadventure.engine;

import at.htl.textadventure.domain.TileLookResult;

import java.util.Optional;

/**
 * Boundary between the backend (HTTP, database, clock) and the game logic.
 *
 * <p>Implementations are pure: they know nothing about HTTP, PostgreSQL or the game clock,
 * and they never persist anything themselves. The backend loads a {@link GameState},
 * calls {@link #execute(EngineRequest)}, saves what changed in
 * {@link EngineResult.Accepted#updatedState()} and only then answers the HTTP request.
 * A {@link EngineResult.Rejected} result must not change any stored state (E02-04, E04-06, E01-05).
 */
public interface GameEngine {

    /** Validates and executes one typed command against the given state. */
    EngineResult execute(EngineRequest request);

    /**
     * Read-only view of the player's current tile and its four neighbours, used for
     * {@code GET /api/game/view} and for the {@code view} of an accepted command.
     * Empty if the stored position does not exist in the world.
     */
    Optional<TileLookResult> view(GameState gameState);

    /**
     * Read-only backpack contents with weight and carry limit, sent to the frontend together
     * with an accepted {@code inventory} command (E05-02, E05-04, E13-06). Uses the same weights
     * as the text of that command.
     */
    InventoryView inventory(GameState gameState);
}
