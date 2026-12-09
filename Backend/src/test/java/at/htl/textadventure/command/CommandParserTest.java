package at.htl.textadventure.command;

import at.htl.textadventure.domain.Direction;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CommandParserTest {

    private final CommandParser parser = new CommandParser();

    @ParameterizedTest
    @MethodSource("movementPhrases")
    @DisplayName("E01-03 / E02-03: maps direction phrases to one of four typed directions")
    void parsesMovementPhrases(String text, Direction expectedDirection) {
        var parsed = parser.parse(text);

        assertTrue(parsed.isPresent());
        var move = assertInstanceOf(GameCommand.Move.class, parsed.get());
        assertEquals(expectedDirection, move.direction());
    }

    static Stream<org.junit.jupiter.params.provider.Arguments> movementPhrases() {
        return Stream.of(
                org.junit.jupiter.params.provider.Arguments.of("north", Direction.NORTH),
                org.junit.jupiter.params.provider.Arguments.of("Go north", Direction.NORTH),
                org.junit.jupiter.params.provider.Arguments.of("up", Direction.NORTH),
                org.junit.jupiter.params.provider.Arguments.of("eastward", Direction.EAST),
                org.junit.jupiter.params.provider.Arguments.of("to the right", Direction.EAST),
                org.junit.jupiter.params.provider.Arguments.of("south", Direction.SOUTH),
                org.junit.jupiter.params.provider.Arguments.of("down", Direction.SOUTH),
                org.junit.jupiter.params.provider.Arguments.of("westward", Direction.WEST),
                org.junit.jupiter.params.provider.Arguments.of("to the left", Direction.WEST),
                org.junit.jupiter.params.provider.Arguments.of("go n", Direction.NORTH),
                org.junit.jupiter.params.provider.Arguments.of("go e", Direction.EAST),
                org.junit.jupiter.params.provider.Arguments.of("go s", Direction.SOUTH),
                org.junit.jupiter.params.provider.Arguments.of("go w", Direction.WEST),
                org.junit.jupiter.params.provider.Arguments.of("move e", Direction.EAST),
                org.junit.jupiter.params.provider.Arguments.of("walk to the north", Direction.NORTH),
                org.junit.jupiter.params.provider.Arguments.of("go to the left", Direction.WEST),
                org.junit.jupiter.params.provider.Arguments.of("head southwards", Direction.SOUTH),
                org.junit.jupiter.params.provider.Arguments.of("go up", Direction.NORTH));
    }

    @Test
    @DisplayName("E01-02: recognizes look case-insensitively and trims extra whitespace")
    void parsesLook() {
        assertInstanceOf(GameCommand.Look.class, parser.parse("  LOOK  ").orElseThrow());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " \t\n", "fly to the moon", "go somewhere", "I fly to the moon", "go", "go to", "go e e"})
    @DisplayName("E01-05 / E01-06: leaves unsupported and empty input unrecognized")
    void rejectsUnrecognizedInput(String text) {
        assertTrue(parser.parse(text).isEmpty());
    }

    @Test
    @DisplayName("NFR-06: rejects text longer than the parser input limit")
    void rejectsOverlongInput() {
        assertTrue(parser.parse("x".repeat(1001)).isEmpty());
    }

    @Test
    @DisplayName("NFR-06: accepts text at the parser input limit")
    void acceptsInputAtLengthLimit() {
        String input = " ".repeat(996) + "look";

        assertInstanceOf(GameCommand.Look.class, parser.parse(input).orElseThrow());
    }

    @Test
    @DisplayName("NFR-06: 201-1000 code units are parsed; overlong input is never truncated to a valid command")
    void sharesApiLengthLimitWithoutTruncation() {
        assertInstanceOf(GameCommand.Look.class, parser.parse(" ".repeat(197) + "look").orElseThrow());
        assertTrue(parser.parse("look" + " ".repeat(997)).isEmpty());
        assertTrue(parser.parse("x".repeat(999) + "\uD83D\uDDDD").isEmpty());
    }
}
