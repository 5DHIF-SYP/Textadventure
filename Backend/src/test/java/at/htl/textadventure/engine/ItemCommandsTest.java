package at.htl.textadventure.engine;

import at.htl.textadventure.command.CommandParser;
import at.htl.textadventure.command.GameCommand;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static at.htl.textadventure.engine.DefaultGameEngineTest.assertRejected;
import static at.htl.textadventure.engine.TestWorld.at;
import static at.htl.textadventure.engine.TestWorld.run;
import static at.htl.textadventure.engine.TestWorld.start;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

class ItemCommandsTest {

    @Test
    @DisplayName("E05-05 / E10-04: picking up moves the item from the shared world into the backpack")
    void pickUpMovesItemIntoInventory() {
        var accepted = accepted(run(start(), new GameCommand.PickUp("flashlight")));

        assertEquals(Map.of("flashlight", 1), accepted.updatedState().player().inventory());
        assertFalse(accepted.updatedState().world().itemsOn("hall").containsKey("flashlight"));
        assertEquals(List.of(EngineMessage.of("engine.pick-up", "Flashlight")), accepted.messages());
    }

    @Test
    @DisplayName("E10-04: once taken, the item is gone for the next player too")
    void takenItemIsGoneForOthers() {
        var afterFirstPlayer = accepted(run(start(), new GameCommand.PickUp("flashlight"))).updatedState();
        var secondPlayer = afterFirstPlayer.withPlayer(PlayerState.startingAt("hall"));

        assertRejected(run(secondPlayer, new GameCommand.PickUp("flashlight")), RejectionCode.NOT_HERE);
    }

    @Test
    @DisplayName("E01-02: player words and stable keys both work as targets")
    void resolvesNamesAndKeys() {
        var classroom = at("classroom");

        assertEquals(Map.of("chalk", 1),
                accepted(run(classroom, new GameCommand.PickUp("the Chalk"))).updatedState().player().inventory());
        assertEquals(Map.of("key", 1),
                accepted(run(classroom, new GameCommand.PickUp("key"))).updatedState().player().inventory());
    }

    @Test
    @DisplayName("E04-06: objects and NPCs cannot be picked up")
    void objectsAndNpcsCannotBeTaken() {
        var rejected = assertInstanceOf(EngineResult.Rejected.class,
                run(at("classroom"), new GameCommand.PickUp("blackboard")));

        assertEquals(RejectionCode.CANNOT_TAKE, rejected.code());
        assertEquals(List.of(EngineMessage.of("engine.rejected.cannot-take", "Blackboard")), rejected.messages());
        assertRejected(run(at("classroom"), new GameCommand.PickUp("teacher")), RejectionCode.CANNOT_TAKE);
    }

    @Test
    @DisplayName("E04-06: something that is not here cannot be picked up")
    void missingItemIsNotHere() {
        assertRejected(run(start(), new GameCommand.PickUp("chalk")), RejectionCode.NOT_HERE);
    }

    @Test
    @DisplayName("E05-04: an item over the weight limit is rejected and nothing changes")
    void tooHeavyItemIsRejected() {
        var state = start();

        var rejected = assertInstanceOf(EngineResult.Rejected.class, run(state, new GameCommand.PickUp("anvil")));

        assertEquals(RejectionCode.TOO_HEAVY, rejected.code());
        assertEquals(List.of("Anvil"), rejected.args());
    }

    @Test
    @DisplayName("E05-03: a player cannot carry more than maxStack of an item")
    void stackLimitIsEnforced() {
        var holdingKey = at("classroom").withPlayer(new PlayerState("classroom", Map.of("key", 1), Map.of()));

        assertRejected(run(holdingKey, new GameCommand.PickUp("key")), RejectionCode.STACK_FULL);
    }

    @Test
    @DisplayName("E01-07: words that match more than one thing ask which one is meant")
    void ambiguousWordsAreNotGuessed() {
        var rejected = assertInstanceOf(EngineResult.Rejected.class, run(at("storage"), new GameCommand.PickUp("pen")));

        assertEquals(RejectionCode.AMBIGUOUS, rejected.code());
        assertEquals(List.of("Blue Pen or Red Pen"), rejected.args());
        assertEquals(Map.of("red-pen", 1),
                accepted(run(at("storage"), new GameCommand.PickUp("red pen"))).updatedState().player().inventory());
    }

    @Test
    @DisplayName("E01-05 / NFR-10: repeated words do not crash and are resolved like single ones")
    void repeatedWordsAreResolved() {
        GameCommand command = new CommandParser().parse("take red red pen").orElseThrow();

        assertEquals(Map.of("red-pen", 1),
                accepted(run(at("storage"), command)).updatedState().player().inventory());
    }

    @Test
    @DisplayName("E01-07 / E04-06: a stable key is never resolved to another item with a similar name")
    void stableKeyDoesNotMatchOtherNames() {
        assertRejected(run(besideBigBattery(), new GameCommand.PickUp("battery")), RejectionCode.NOT_HERE);
    }

    @Test
    @DisplayName("E01-02: words that are not a stable key still find the item by name")
    void nameStillFindsItem() {
        for (String words : List.of("big battery", "big", "Big Battery", "big-battery")) {
            var accepted = accepted(run(besideBigBattery(), new GameCommand.PickUp(words)));

            assertEquals(Map.of("battery", 1, "big-battery", 1), accepted.updatedState().player().inventory());
            assertEquals(Map.of(), accepted.updatedState().world().itemsOn("storage"));
        }
    }

    /** The player carries the battery; only the big battery lies here. */
    private static GameState besideBigBattery() {
        GameState state = at("storage").withPlayer(new PlayerState("storage", Map.of("battery", 1), Map.of()));
        return state.withWorld(state.world().withItemsOn("storage", Map.of("big-battery", 1)));
    }

    @Test
    @DisplayName("E05-05: dropping puts the item on the current tile for everyone")
    void dropPutsItemOnTile() {
        var carrying = at("classroom").withPlayer(new PlayerState("classroom", Map.of("battery", 2), Map.of()));

        var accepted = accepted(run(carrying, new GameCommand.Drop("battery")));

        assertEquals(Map.of("battery", 1), accepted.updatedState().player().inventory());
        assertEquals(1, accepted.updatedState().world().itemsOn("classroom").get("battery"));
        assertEquals(List.of(EngineMessage.of("engine.drop", "Battery")), accepted.messages());
    }

    @Test
    @DisplayName("E04-06: dropping something not carried is rejected")
    void dropRequiresItemInInventory() {
        assertRejected(run(start(), new GameCommand.Drop("chalk")), RejectionCode.NOT_CARRIED);
    }

    @Test
    @DisplayName("E05-04 / E05-09: inventory lists the items and the weight")
    void inventoryShowsItemsAndWeight() {
        var carrying = start().withPlayer(new PlayerState("hall", Map.of("flashlight", 1, "battery", 3), Map.of()));

        var accepted = accepted(run(carrying, new GameCommand.Inventory()));

        assertEquals(List.of(EngineMessage.of("engine.inventory", "Battery (3), Flashlight"),
                        EngineMessage.of("engine.inventory.weight", "0.8", "20")),
                accepted.messages());
        assertEquals(carrying, accepted.updatedState());
    }

    @Test
    @DisplayName("E05-09: an empty backpack says so")
    void emptyInventory() {
        var accepted = accepted(run(start(), new GameCommand.Inventory()));

        assertEquals(List.of(EngineMessage.of("engine.inventory.empty"),
                EngineMessage.of("engine.inventory.weight", "0", "20")), accepted.messages());
    }

    @Test
    @DisplayName("E04-02: look at shows the look text of objects and the description of items and NPCs")
    void lookAtDescribesThings() {
        var classroom = at("classroom").withPlayer(new PlayerState("classroom", Map.of("battery", 1), Map.of()));

        assertEquals(EngineMessage.of("engine.look-at", "Blackboard", "Someone wrote: Exam on Friday."),
                accepted(run(classroom, new GameCommand.LookAt("blackboard"))).messages().getFirst());
        assertEquals(EngineMessage.of("engine.look-at", "Chalk", "Chalk description"),
                accepted(run(classroom, new GameCommand.LookAt("chalk"))).messages().getFirst());
        assertEquals(EngineMessage.of("engine.look-at", "Battery", "Battery description"),
                accepted(run(classroom, new GameCommand.LookAt("battery"))).messages().getFirst());
        assertEquals(EngineMessage.of("engine.look-at", "The Teacher", "A tired teacher."),
                accepted(run(classroom, new GameCommand.LookAt("teacher"))).messages().getFirst());
        assertRejected(run(classroom, new GameCommand.LookAt("anvil")), RejectionCode.NOT_HERE);
    }

    private static EngineResult.Accepted accepted(EngineResult result) {
        return assertInstanceOf(EngineResult.Accepted.class, result);
    }
}
