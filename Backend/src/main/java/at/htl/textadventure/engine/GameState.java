package at.htl.textadventure.engine;

import java.util.Objects;

/**
 * Everything the engine needs for one command: the acting player and the shared world.
 *
 * <p>The backend loads it from PostgreSQL before each command and saves what changed afterwards.
 * Static content ({@code GameContent}) is not part of it and stays in memory.
 */
public record GameState(PlayerState player, WorldState world) {

    public GameState {
        Objects.requireNonNull(player, "player must not be null");
        Objects.requireNonNull(world, "world must not be null");
    }

    public GameState withPlayer(PlayerState newPlayer) {
        return new GameState(newPlayer, world);
    }

    public GameState withWorld(WorldState newWorld) {
        return new GameState(player, newWorld);
    }
}
