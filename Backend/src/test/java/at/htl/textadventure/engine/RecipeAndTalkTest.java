package at.htl.textadventure.engine;

import at.htl.textadventure.command.GameCommand;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static at.htl.textadventure.engine.DefaultGameEngineTest.assertRejected;
import static at.htl.textadventure.engine.TestWorld.at;
import static at.htl.textadventure.engine.TestWorld.run;
import static at.htl.textadventure.engine.TestWorld.start;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class RecipeAndTalkTest {

    private static GameState carrying(String tile, Map<String, Integer> inventory) {
        return at(tile).withPlayer(new PlayerState(tile, inventory, Map.of()));
    }

    @Test
    @DisplayName("E05-06 / E05-08: combining flashlight and battery creates a working flashlight and uses both up")
    void combineCreatesResult() {
        var state = carrying("hall", Map.of("flashlight", 1, "battery", 2));

        var accepted = accepted(run(state, new GameCommand.CombineItems("battery", "flashlight")));

        assertEquals(Map.of("battery", 1, "working-flashlight", 1), accepted.updatedState().player().inventory());
        assertEquals(List.of(EngineMessage.of("engine.recipe.result", "Working Flashlight")), accepted.messages());
    }

    @Test
    @DisplayName("E05-06: use X with Y works like combine")
    void useWithItemCombines() {
        var state = carrying("hall", Map.of("flashlight", 1, "battery", 1));

        var accepted = accepted(run(state, new GameCommand.UseItem("flashlight", Optional.of("battery"))));

        assertEquals(Map.of("working-flashlight", 1), accepted.updatedState().player().inventory());
    }

    @Test
    @DisplayName("E05-06: using chalk on the blackboard follows the recipe and keeps the chalk")
    void useOnObject() {
        var state = carrying("classroom", Map.of("chalk", 1));

        var accepted = accepted(run(state, new GameCommand.UseItem("chalk", Optional.of("blackboard"))));

        assertEquals(Map.of("chalk", 1), accepted.updatedState().player().inventory());
        assertEquals(List.of(EngineMessage.of("engine.recipe.done", "Write on the blackboard")), accepted.messages());
    }

    @Test
    @DisplayName("E05-07 / E04-06: without a matching recipe nothing happens and nothing changes")
    void noRecipeMeansNoEffect() {
        var state = carrying("classroom", Map.of("chalk", 1, "battery", 1));

        assertRejected(run(state, new GameCommand.UseItem("battery", Optional.empty())), RejectionCode.NO_EFFECT);
        assertRejected(run(state, new GameCommand.CombineItems("chalk", "battery")), RejectionCode.NO_EFFECT);
        assertRejected(run(state, new GameCommand.CombineItems("chalk", "chalk")), RejectionCode.NO_EFFECT);
    }

    @Test
    @DisplayName("E05-07: the first item must be carried and the second must be carried or visible")
    void combineChecksInventoryAndVisibility() {
        var state = carrying("hall", Map.of("flashlight", 1));

        assertRejected(run(state, new GameCommand.CombineItems("battery", "flashlight")), RejectionCode.NOT_CARRIED);
        assertRejected(run(state, new GameCommand.UseItem("flashlight", Optional.of("blackboard"))),
                RejectionCode.NOT_HERE);
    }

    @Test
    @DisplayName("E06-02 / E06-08: talking shows the dialog and remembers the progress per player")
    void talkFollowsDialog() {
        var first = accepted(run(at("classroom"), new GameCommand.Talk("teacher")));

        assertEquals(List.of(EngineMessage.of("engine.talk", "The Teacher", "Good morning."),
                EngineMessage.of("engine.talk.choices", "1: Ask for help / 2: Leave", "The Teacher")), first.messages());
        assertEquals(Map.of("teacher-01", "help"), first.updatedState().player().dialogNodes());

        var second = accepted(run(first.updatedState(), new GameCommand.Talk("the teacher")));

        assertEquals(List.of(EngineMessage.of("engine.talk", "The Teacher", "Look around the classroom.")),
                second.messages());
        assertEquals(Map.of("teacher-01", "help"), second.updatedState().player().dialogNodes());
        assertEquals(first.messages(), accepted(run(second.updatedState(), new GameCommand.Talk("teacher"))).messages());
    }

    @Test
    @DisplayName("E06-02: an NPC without a dialog has nothing to say, an absent NPC is not here")
    void talkWithoutDialogOrNpc() {
        assertEquals(List.of(EngineMessage.of("engine.talk.silent", "The Janitor")),
                accepted(run(start(), new GameCommand.Talk("janitor"))).messages());
        assertRejected(run(start(), new GameCommand.Talk("teacher")), RejectionCode.NOT_HERE);
    }

    @Test
    @DisplayName("E13-11: help explains the commands and changes nothing")
    void help() {
        var accepted = accepted(run(start(), new GameCommand.Help()));

        assertEquals(List.of(EngineMessage.of("engine.help")), accepted.messages());
        assertEquals(start(), accepted.updatedState());
    }

    private static EngineResult.Accepted accepted(EngineResult result) {
        return assertInstanceOf(EngineResult.Accepted.class, result);
    }
}
