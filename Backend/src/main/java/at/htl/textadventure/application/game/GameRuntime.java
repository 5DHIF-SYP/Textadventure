package at.htl.textadventure.application.game;

import at.htl.textadventure.engine.GameEngine;
import at.htl.textadventure.engine.GameState;
import at.htl.textadventure.persistence.PlayerState;

/**
 * Content/persistence contract implemented by PersistentGameRuntime when an external
 * content directory is configured. V5 snapshots restore all fields used by the engine.
 * Missing saved state must fail instead of being replaced with an empty snapshot.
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

    default java.util.Map<String,at.htl.textadventure.domain.QuestProgressRules.Progress> quests(PlayerState player) { return java.util.Map.of(); }

    /** Add only current-tile visible entities; test/limited adapters may retain the basic projection. */
    default GameView enrich(GameView view, PlayerState player, GameState state) { return view; }

    /** Minimal allowlisted AI context; limited adapters must not invent content. */
    default java.util.Optional<at.htl.textadventure.ai.InterpretationContext> interpretationContext(PlayerState player, GameState state) {
        return java.util.Optional.empty();
    }
}
