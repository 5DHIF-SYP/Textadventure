package at.htl.textadventure.command;

import at.htl.textadventure.domain.Direction;

import java.util.Locale;
import java.util.Optional;

public class CommandParser {

    private static final int MAX_INPUT_LENGTH = 200;

    public Optional<GameCommand> parse(String input) {
        if (input == null || input.isBlank() || input.length() > MAX_INPUT_LENGTH) {
            return Optional.empty();
        }

        String normalized = input.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        if (normalized.equals("look")) {
            return Optional.of(new GameCommand.Look());
        }

        return directionFor(normalized).map(GameCommand.Move::new);
    }

    private Optional<Direction> directionFor(String input) {
        return switch (input) {
            case "north", "northward", "go north", "move north", "up" -> Optional.of(Direction.NORTH);
            case "east", "eastward", "go east", "move east", "right", "to the right" -> Optional.of(Direction.EAST);
            case "south", "southward", "go south", "move south", "down" -> Optional.of(Direction.SOUTH);
            case "west", "westward", "go west", "move west", "left", "to the left" -> Optional.of(Direction.WEST);
            default -> Optional.empty();
        };
    }
}
