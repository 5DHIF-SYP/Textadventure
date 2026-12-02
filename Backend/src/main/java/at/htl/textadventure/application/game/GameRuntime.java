package at.htl.textadventure.application.game;

import at.htl.textadventure.engine.GameEngine;
import at.htl.textadventure.engine.GameState;
import at.htl.textadventure.persistence.PlayerState;

/**
 * Integration contract for the content/persistence owners. No production adapter
 * exists yet: V1-V4 cannot restore all inventory, dialogue, NPC and item state.
 * Never implement this by replacing missing saved state with initial/empty state.
 */
public interface GameRuntime {
    /** A real engine bound to the requested world's validated authored content. */
    GameEngine engineFor(String worldKey);

    /** Load the complete authoritative snapshot. Must also work in a read-only transaction. */
    GameState load(PlayerState player);

    /**
     * Save every changed persistent field atomically, checking the player's version.
     * Called under the world lock, only for a changed Accepted result. Must join
     * the caller's transaction; never commit independently or persist derived occupancy.
     */
    void save(PlayerState previous, GameState before, GameState after);
}
