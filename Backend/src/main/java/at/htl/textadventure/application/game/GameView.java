package at.htl.textadventure.application.game;

import at.htl.textadventure.domain.Direction;

import java.util.Map;
import java.util.List;

/** Allowlisted player-visible text, never a serialized persistence/engine snapshot. */
public record GameView(Location location, Map<Direction, String> directions, CalendarTime gameTime,
                       List<VisibleEntity> objects, List<VisibleEntity> npcs, List<VisiblePlayer> players, List<String> interactions) {
    public GameView(Location location,Map<Direction,String> directions,CalendarTime time,List<VisibleEntity> objects,List<VisibleEntity> npcs,List<VisiblePlayer> players) {
        this(location,directions,time,objects,npcs,players,null);
    }
    public GameView(Location location, Map<Direction, String> directions) {
        this(location, directions, null, null, null, null);
    }
    public GameView(Location location, Map<Direction, String> directions, CalendarTime time) {
        this(location, directions, time, null, null, null);
    }
    public GameView {
        directions = Map.copyOf(directions);
        objects = objects == null ? null : List.copyOf(objects);
        npcs = npcs == null ? null : List.copyOf(npcs);
        players = players == null ? null : List.copyOf(players);
        interactions = interactions == null ? null : List.copyOf(interactions);
    }

    /** {@code position} is the player's own tile coordinate for the map marker; null when unknown. */
    public record Location(String name, String description, Position position) {
        public Location(String name, String description) {
            this(name, description, null);
        }
    }

    /** Authored tile coordinate: x/y on the floor grid, z selects the floor (0 = EG, 1 = OG). */
    public record Position(int x, int y, int z) { }

    public record CalendarTime(long day, String date, String time) { }
    public record VisibleEntity(String name, String description) { }
    public record VisiblePlayer(String name) { }
}
