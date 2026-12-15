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

    public record Location(String name, String description) {
    }

    public record CalendarTime(long day, String date, String time) { }
    public record VisibleEntity(String name, String description) { }
    public record VisiblePlayer(String name) { }
}
