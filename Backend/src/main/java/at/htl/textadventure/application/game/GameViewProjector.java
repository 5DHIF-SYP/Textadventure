package at.htl.textadventure.application.game;

import at.htl.textadventure.domain.Direction;
import at.htl.textadventure.domain.TileLookResult;
import at.htl.textadventure.persistence.WorldDefinitionRepository;
import at.htl.textadventure.time.GameClockService;
import java.time.format.DateTimeFormatter;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;

import static at.htl.textadventure.application.game.GameBoundaryException.Reason.WORLD_UNAVAILABLE;

@Component
public class GameViewProjector {
    private final WorldDefinitionRepository definitions;
    private final MessageSource messages;
    private final GameClockService clock;

    public GameViewProjector(WorldDefinitionRepository definitions, MessageSource messages, GameClockService clock) {
        this.definitions = definitions;
        this.messages = messages;
        this.clock = clock;
    }

    /** Location-only projection when no complete engine runtime is registered. */
    public GameView location(String worldKey, String tileKey) {
        var tile = definitions.findTile(worldKey, tileKey)
                .orElseThrow(() -> new GameBoundaryException(WORLD_UNAVAILABLE));
        return new GameView(new GameView.Location(roomName(worldKey, tileKey), tile.description(),
                new GameView.Position(tile.x(), tile.y(), tile.z())), Map.of(), time(worldKey));
    }

    /** The engine owns visibility; only its view's descriptions pass through this boundary. */
    public GameView fromEngine(String worldKey, String expectedTileKey, TileLookResult view) {
        if (!view.currentTile().key().equals(expectedTileKey)) {
            throw new GameBoundaryException(WORLD_UNAVAILABLE);
        }
        var directions = new EnumMap<Direction, String>(Direction.class);
        for (var surrounding : view.surroundings()) {
            String description = surrounding.tile().map(tile -> tile.description()).orElseGet(() ->
                    messages.getMessage("game.direction.none", null, Locale.ENGLISH));
            if (directions.put(surrounding.direction(), description) != null) {
                throw new GameBoundaryException(WORLD_UNAVAILABLE);
            }
        }
        if (directions.size() != Direction.values().length) {
            throw new GameBoundaryException(WORLD_UNAVAILABLE);
        }
        var tile = definitions.findTile(worldKey, expectedTileKey)
                .orElseThrow(() -> new GameBoundaryException(WORLD_UNAVAILABLE));
        return new GameView(new GameView.Location(roomName(worldKey, expectedTileKey), view.currentTile().description(),
                new GameView.Position(tile.x(), tile.y(), tile.z())), directions, time(worldKey));
    }

    private GameView.CalendarTime time(String worldKey) {
        var current = clock.current(worldKey);
        return new GameView.CalendarTime(current.day(), current.date().toString(),
                current.time().format(DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)));
    }

    private String roomName(String worldKey, String tileKey) {
        var tile = definitions.findTile(worldKey, tileKey)
                .orElseThrow(() -> new GameBoundaryException(WORLD_UNAVAILABLE));
        return definitions.findRoom(worldKey, tile.roomKey())
                .orElseThrow(() -> new GameBoundaryException(WORLD_UNAVAILABLE)).name();
    }
}
