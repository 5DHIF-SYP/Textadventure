package at.htl.textadventure.application.game;

import at.htl.textadventure.domain.Direction;

import java.util.Map;

/** Allowlisted player-visible text, never a serialized persistence/engine snapshot. */
public record GameView(Location location, Map<Direction, String> directions, CalendarTime gameTime) {
    public GameView(Location location, Map<Direction, String> directions) {
        this(location, directions, null);
    }
    public GameView {
        directions = Map.copyOf(directions);
    }

    public record Location(String name, String description) {
    }

    public record CalendarTime(long day, String date, String time) { }
}
