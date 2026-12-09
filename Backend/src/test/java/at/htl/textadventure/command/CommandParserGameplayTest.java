package at.htl.textadventure.command;

import at.htl.textadventure.domain.Direction;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Optional;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Commands added for items, NPCs and help. The original look/move cases stay in CommandParserTest. */
class CommandParserGameplayTest {

    private final CommandParser parser = new CommandParser();

    @ParameterizedTest
    @MethodSource("phrases")
    @DisplayName("E01-02 / E04-05 / E05-09 / E06-02 / E13-11: maps English phrases to typed commands")
    void parsesGameplayPhrases(String text, GameCommand expected) {
        assertEquals(Optional.of(expected), parser.parse(text));
    }

    static Stream<Arguments> phrases() {
        return Stream.of(
                Arguments.of("look around", new GameCommand.Look()),
                Arguments.of("l", new GameCommand.Look()),
                Arguments.of("n", new GameCommand.Move(Direction.NORTH)),
                Arguments.of("go east!", new GameCommand.Move(Direction.EAST)),
                Arguments.of("open door", new GameCommand.Open("door")),
                Arguments.of("Open the locker.", new GameCommand.Open("locker")),
                Arguments.of("give chalk to teacher", new GameCommand.Give("chalk", "teacher")),
                Arguments.of("give the chalk to the teacher", new GameCommand.Give("chalk", "teacher")),
                Arguments.of("hand over red pen to Mr Smith", new GameCommand.Give("red pen", "mr smith")),
                Arguments.of("look at the blackboard", new GameCommand.LookAt("blackboard")),
                Arguments.of("Examine Chalk.", new GameCommand.LookAt("chalk")),
                Arguments.of("x key", new GameCommand.LookAt("key")),
                Arguments.of("take the chalk", new GameCommand.PickUp("chalk")),
                Arguments.of("pick up red pen", new GameCommand.PickUp("red pen")),
                Arguments.of("pick the key up", new GameCommand.PickUp("key")),
                Arguments.of("grab a battery", new GameCommand.PickUp("battery")),
                Arguments.of("drop my chalk", new GameCommand.Drop("chalk")),
                Arguments.of("put down the key", new GameCommand.Drop("key")),
                Arguments.of("inventory", new GameCommand.Inventory()),
                Arguments.of("i", new GameCommand.Inventory()),
                Arguments.of("show backpack", new GameCommand.Inventory()),
                Arguments.of("Show me my backpack", new GameCommand.Inventory()),
                Arguments.of("show my inventory", new GameCommand.Inventory()),
                Arguments.of("What am I carrying?", new GameCommand.Inventory()),
                Arguments.of("use the key", new GameCommand.UseItem("key", Optional.empty())),
                Arguments.of("use chalk on the blackboard", new GameCommand.UseItem("chalk", Optional.of("blackboard"))),
                Arguments.of("use flashlight with battery", new GameCommand.UseItem("flashlight", Optional.of("battery"))),
                Arguments.of("combine flashlight with battery", new GameCommand.CombineItems("flashlight", "battery")),
                Arguments.of("combine the flashlight and the battery", new GameCommand.CombineItems("flashlight", "battery")),
                Arguments.of("talk to the teacher", new GameCommand.Talk("teacher")),
                Arguments.of("speak with janitor", new GameCommand.Talk("janitor")),
                Arguments.of("help", new GameCommand.Help()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"take", "take the", "use", "use chalk on", "combine chalk", "combine with battery",
            "talk", "talk to", "look at", "drop the", "dance with the teacher"})
    @DisplayName("E01-05: commands without a target or unknown verbs are not guessed")
    void rejectsIncompleteCommands(String text) {
        assertTrue(parser.parse(text).isEmpty(), "should not parse: " + text);
    }
}
