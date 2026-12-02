package at.htl.textadventure.engine;

import at.htl.textadventure.command.GameCommand;
import at.htl.textadventure.domain.Direction;
import at.htl.textadventure.domain.Tile;
import at.htl.textadventure.domain.TileConnection;
import at.htl.textadventure.domain.WorldMap;
import at.htl.textadventure.worlddefinition.DialogDefinition;
import at.htl.textadventure.worlddefinition.ExitLock;
import at.htl.textadventure.worlddefinition.GameContent;
import at.htl.textadventure.worlddefinition.ItemDefinition;
import at.htl.textadventure.worlddefinition.NpcDefinition;
import at.htl.textadventure.worlddefinition.ObjectDefinition;
import at.htl.textadventure.worlddefinition.RecipeDefinition;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Small test world, not real story content.
 *
 * <pre>
 *            storage (locked from the hall, needs "key")
 *               |
 *   [no exit] - hall - classroom
 * </pre>
 */
public final class TestWorld {

    public static final GameContent CONTENT = content();
    public static final GameEngine ENGINE = new DefaultGameEngine(CONTENT);

    private TestWorld() {
    }

    /** A new player in the hall of a world nobody has played yet. */
    public static GameState start() {
        return new GameState(PlayerState.startingAt("hall"), WorldState.initial(CONTENT));
    }

    public static GameState at(String tileKey) {
        return start().withPlayer(PlayerState.startingAt(tileKey));
    }

    public static EngineResult run(GameState state, GameCommand command) {
        return ENGINE.execute(new EngineRequest(state, command));
    }

    private static GameContent content() {
        WorldMap world = new WorldMap(
                List.of(
                        new Tile("hall", "A long hall.", true, false),
                        new Tile("classroom", "A classroom with a blackboard.", true, false),
                        new Tile("storage", "A dusty storage room.", true, false)),
                List.of(
                        new TileConnection("hall", Direction.EAST, "classroom"),
                        new TileConnection("classroom", Direction.WEST, "hall"),
                        new TileConnection("hall", Direction.NORTH, "storage"),
                        new TileConnection("storage", Direction.SOUTH, "hall")));

        return GameContent.builder(world, "hall")
                .carryCapacityKg(20)
                .item(item("chalk", "Chalk", 0.05, 1, "classroom"))
                .item(item("key", "Key", 0.1, 1, "classroom"))
                .item(item("flashlight", "Flashlight", 0.5, 1, "hall"))
                .item(item("battery", "Battery", 0.1, 10, "hall"))
                .item(item("big-battery", "Big Battery", 1, 1, null))
                .item(item("anvil", "Anvil", 25, 1, "hall"))
                .item(item("working-flashlight", "Working Flashlight", 0.6, 1, null))
                .item(item("blue-pen", "Blue Pen", 0.01, 1, "storage"))
                .item(item("red-pen", "Red Pen", 0.01, 1, "storage"))
                .object(new ObjectDefinition("blackboard", "Blackboard", "A green blackboard.", "classroom",
                        Optional.of("Someone wrote: Exam on Friday.")))
                .npc(new NpcDefinition("teacher-01", "The Teacher", "A tired teacher.",
                        Optional.of("classroom"), Optional.of("teacher-intro")))
                .npc(new NpcDefinition("janitor", "The Janitor", "He is sweeping.",
                        Optional.of("hall"), Optional.empty()))
                .dialog(new DialogDefinition("teacher-intro", List.of(
                        new DialogDefinition.Node("start", "Good morning.", List.of(
                                new DialogDefinition.Choice("Ask for help", Optional.of("help")),
                                new DialogDefinition.Choice("Leave", Optional.empty()))),
                        new DialogDefinition.Node("help", "Look around the classroom.", List.of()))))
                .recipe(new RecipeDefinition("charged-flashlight", "Charge flashlight",
                        Set.of("flashlight", "battery"), Optional.empty(), Optional.of("working-flashlight"), true))
                .recipe(new RecipeDefinition("write-on-board", "Write on the blackboard",
                        Set.of("chalk"), Optional.of("blackboard"), Optional.empty(), false))
                .lock(new ExitLock("hall", Direction.NORTH, "key"))
                .build();
    }

    private static ItemDefinition item(String key, String name, double weight, int maxStack, String tile) {
        return new ItemDefinition(key, name, name + " description", weight, maxStack, Optional.ofNullable(tile));
    }
}
