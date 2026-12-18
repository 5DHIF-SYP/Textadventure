package at.htl.textadventure.api.dto;

import at.htl.textadventure.application.game.GameView;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record GameViewResponse(Location location, Map<String, String> directions, GameView.CalendarTime gameTime,
                               java.util.List<GameView.VisibleEntity> objects, java.util.List<GameView.VisibleEntity> npcs,
                               java.util.List<GameView.VisiblePlayer> players, java.util.List<String> interactions) {
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Location(String name, String description, GameView.Position position) {
    }

    public static GameViewResponse from(GameView view) {
        Map<String, String> directions = new TreeMap<>();
        view.directions().forEach((direction, description) -> directions.put(direction.name().toLowerCase(Locale.ROOT), description));
        return new GameViewResponse(new Location(view.location().name(), view.location().description(), view.location().position()),
                directions.isEmpty() ? null : Map.copyOf(directions), view.gameTime(), view.objects(), view.npcs(), view.players(),view.interactions());
    }
}
