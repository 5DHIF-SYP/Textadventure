package at.htl.textadventure.application.game;

import at.htl.textadventure.domain.Direction;

import java.util.Map;

/** Allowlisted player-visible text, never a serialized persistence/engine snapshot. */
public record GameView(Location location, Map<Direction, String> directions) {
    public GameView {
        directions = Map.copyOf(directions);
    }

    public record Location(String name, String description) {
    }
}
