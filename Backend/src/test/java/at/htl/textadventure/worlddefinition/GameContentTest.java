package at.htl.textadventure.worlddefinition;

import at.htl.textadventure.domain.Direction;
import at.htl.textadventure.domain.Tile;
import at.htl.textadventure.domain.WorldMap;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameContentTest {

    private static final WorldMap WORLD = new WorldMap(
            List.of(new Tile("main-hall-0-0", "TODO", true, false), new Tile("main-hall-1-0", "TODO", true, false)),
            List.of());

    @Test
    @DisplayName("E12-05 / NFR-08: content shaped like Story/content-yaml builds and can be looked up by key")
    void buildsValidContent() {
        GameContent content = GameContent.builder(WORLD, "main-hall-0-0")
                .item(new ItemDefinition("flashlight", "Flashlight", "TODO", 0.5, 1, Optional.of("main-hall-0-0")))
                .item(new ItemDefinition("battery", "Battery", "TODO", 0.1, 10, Optional.empty()))
                .item(new ItemDefinition("working-flashlight", "Working Flashlight", "TODO", 0.6, 1, Optional.empty()))
                .object(new ObjectDefinition("blackboard", "Blackboard", "TODO", "main-hall-0-0", Optional.of("TODO")))
                .recipe(new RecipeDefinition("charged-flashlight", "Charge flashlight", Set.of("flashlight", "battery"),
                        Optional.empty(), Optional.of("working-flashlight"), true))
                .build();

        assertEquals("main-hall-0-0", content.startTileKey());
        assertEquals(20.0, content.carryCapacityKg());
        assertEquals("charged-flashlight", content.recipeFor(Set.of("battery", "flashlight"), Optional.empty())
                .orElseThrow().key());
        assertTrue(content.recipeFor(Set.of("battery"), Optional.empty()).isEmpty());
        assertEquals(List.of("blackboard"), content.objectsOn("main-hall-0-0").stream().map(ObjectDefinition::key).toList());
        assertTrue(content.requiredItemFor("main-hall-0-0", Direction.EAST).isEmpty());
    }

    @Test
    @DisplayName("E12-05: broken references are all reported at once instead of failing during play")
    void reportsEveryBrokenReference() {
        var builder = GameContent.builder(WORLD, "nowhere")
                .item(new ItemDefinition("chalk", "Chalk", "TODO", 0.05, 1, Optional.of("missing-tile")))
                .item(new ItemDefinition("chalk", "Chalk again", "TODO", 0.05, 1, Optional.empty()))
                .npc(new NpcDefinition("teacher-01", "The Teacher", "TODO", Optional.empty(), Optional.of("no-dialog")))
                .dialog(new DialogDefinition("intro", List.of(new DialogDefinition.Node("start", "Hi", List.of(
                        new DialogDefinition.Choice("Go on", Optional.of("missing-node")))))))
                .recipe(new RecipeDefinition("broken", "Broken", Set.of("ghost"), Optional.of("no-object"),
                        Optional.of("no-result"), true))
                .lock(new ExitLock("main-hall-0-0", Direction.EAST, "no-key"));

        var error = assertThrows(IllegalArgumentException.class, builder::build);

        for (String expected : List.of("start tile does not exist: nowhere", "item chalk is placed on unknown tile",
                "duplicate item key chalk", "uses unknown dialog no-dialog", "points to unknown node missing-node",
                "uses unknown item ghost", "targets unknown object no-object", "creates unknown item no-result",
                "needs unknown item no-key")) {
            assertTrue(error.getMessage().contains(expected), "missing error: " + expected + "\n" + error.getMessage());
        }
    }

    @Test
    @DisplayName("NFR-06: definitions reject blank keys and impossible values")
    void definitionsValidateTheirFields() {
        assertThrows(IllegalArgumentException.class,
                () -> new ItemDefinition(" ", "X", "X", 1, 1, Optional.empty()));
        assertThrows(IllegalArgumentException.class,
                () -> new ItemDefinition("x", "X", "X", -1, 1, Optional.empty()));
        assertThrows(IllegalArgumentException.class,
                () -> new ItemDefinition("x", "X", "X", 1, 0, Optional.empty()));
        assertThrows(IllegalArgumentException.class,
                () -> new RecipeDefinition("r", "R", Set.of(), Optional.empty(), Optional.empty(), false));
        assertThrows(IllegalArgumentException.class, () -> new DialogDefinition("d", List.of()));
    }
}
