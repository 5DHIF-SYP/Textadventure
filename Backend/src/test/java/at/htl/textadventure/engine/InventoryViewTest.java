package at.htl.textadventure.engine;

import at.htl.textadventure.command.GameCommand;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Map;

import static at.htl.textadventure.engine.TestWorld.ENGINE;
import static at.htl.textadventure.engine.TestWorld.run;
import static at.htl.textadventure.engine.TestWorld.start;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InventoryViewTest {

    private static final double DELTA = 1e-9;

    @Test
    @DisplayName("E05-02 / E13-06: an empty backpack has no items, no weight and the carry limit")
    void emptyBackpack() {
        InventoryView view = ENGINE.inventory(start());

        assertTrue(view.items().isEmpty());
        assertEquals(0.0, view.weightKg(), DELTA);
        assertEquals(20.0, view.capacityKg(), DELTA);
    }

    @Test
    @DisplayName("E05-02 / E05-04: items are sorted by key with amount and weight per piece")
    void severalItemsWithAmount() {
        GameState carrying = start().withPlayer(
                new PlayerState("hall", Map.of("flashlight", 1, "battery", 3, "chalk", 2), Map.of()));

        InventoryView view = ENGINE.inventory(carrying);

        assertEquals(List.of(
                new InventoryView.Entry("battery", "Battery", 3, 0.1),
                new InventoryView.Entry("chalk", "Chalk", 2, 0.05),
                new InventoryView.Entry("flashlight", "Flashlight", 1, 0.5)), view.items());
        assertEquals(0.9, view.weightKg(), DELTA);
        assertEquals(20.0, view.capacityKg(), DELTA);
    }

    @Test
    @DisplayName("E05-04 / E13-06: weight and capacity match the text of the inventory command")
    void matchesInventoryCommandText() {
        for (GameState state : List.of(
                start(),
                start().withPlayer(new PlayerState("hall", Map.of("flashlight", 1, "battery", 3), Map.of())),
                start().withPlayer(new PlayerState("hall", Map.of("key", 1, "blue-pen", 1, "red-pen", 1), Map.of())))) {

            InventoryView view = ENGINE.inventory(state);
            var accepted = assertInstanceOf(EngineResult.Accepted.class, run(state, new GameCommand.Inventory()));

            assertEquals(EngineMessage.of(MessageKeys.INVENTORY_WEIGHT,
                            kilograms(view.weightKg()), kilograms(view.capacityKg())),
                    accepted.messages().getLast());
        }
    }

    @Test
    @DisplayName("E05-02: keys without an item definition are left out and weigh nothing")
    void unknownKeysAreSkipped() {
        GameState carrying = start().withPlayer(
                new PlayerState("hall", Map.of("battery", 1, "removed-item", 4), Map.of()));

        InventoryView view = ENGINE.inventory(carrying);

        assertEquals(List.of(new InventoryView.Entry("battery", "Battery", 1, 0.1)), view.items());
        assertEquals(0.1, view.weightKg(), DELTA);
    }

    @Test
    @DisplayName("E05-09: reading the inventory view does not change the state")
    void viewIsReadOnly() {
        GameState carrying = start().withPlayer(new PlayerState("hall", Map.of("battery", 2), Map.of()));
        GameState copy = new GameState(carrying.player(), carrying.world());

        ENGINE.inventory(carrying);

        assertEquals(copy, carrying);
    }

    /** Same rounding as the text of the inventory command ("0.8", "20"). */
    private static String kilograms(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }
}
