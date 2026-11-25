package at.htl.textadventure.engine;

import at.htl.textadventure.command.GameCommand;
import at.htl.textadventure.domain.Direction;
import at.htl.textadventure.domain.DirectionalTile;
import at.htl.textadventure.domain.Tile;
import at.htl.textadventure.domain.TileConnection;
import at.htl.textadventure.domain.WorldMap;
import at.htl.textadventure.worlddefinition.GameContent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static at.htl.textadventure.engine.TestWorld.run;
import static at.htl.textadventure.engine.TestWorld.start;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DefaultGameEngineTest {

    @ParameterizedTest
    @EnumSource(Direction.class)
    @DisplayName("E02-02 / E02-03 / E02-05 (engine part): a valid move returns the new tile as updated state")
    void movesOneTileInEachDirection(Direction direction) {
        WorldMap world = new WorldMap(
                List.of(new Tile("start", "Start.", true, false), new Tile("destination", "Goal.", true, false)),
                List.of(new TileConnection("start", direction, "destination")));
        var engine = new DefaultGameEngine(GameContent.builder(world, "start").build());
        var state = new GameState(PlayerState.startingAt("start"), new WorldState(Map.of(), Map.of(), Set.of()));

        var result = engine.execute(new EngineRequest(state, new GameCommand.Move(direction)));

        var accepted = assertInstanceOf(EngineResult.Accepted.class, result);
        assertEquals("destination", accepted.updatedState().player().tileKey());
        assertEquals(EngineMessage.of("engine.move." + direction.name().toLowerCase(Locale.ROOT)),
                accepted.messages().getFirst());
        assertEquals("start", state.player().tileKey());
    }

    @Test
    @DisplayName("E02-05 / E04-04: after a move the player sees what lies on the new tile")
    void moveListsWhatIsVisibleOnTheNewTile() {
        var result = run(start(), new GameCommand.Move(Direction.EAST));

        var accepted = assertInstanceOf(EngineResult.Accepted.class, result);
        assertEquals(List.of(EngineMessage.of("engine.move.east"),
                        EngineMessage.of("engine.visible", "Chalk, Key, Blackboard, The Teacher")),
                accepted.messages());
    }

    @Test
    @DisplayName("E04-01 / E04-04: look lists items, objects and NPCs and does not change the state")
    void lookListsVisibleThings() {
        var state = start();

        var accepted = assertInstanceOf(EngineResult.Accepted.class, run(state, new GameCommand.Look()));

        assertEquals(state, accepted.updatedState());
        assertEquals(List.of(EngineMessage.of("engine.look"),
                        EngineMessage.of("engine.visible", "Anvil, Battery, Flashlight, The Janitor")),
                accepted.messages());
    }

    @Test
    @DisplayName("E04-04: an empty tile says that there is nothing special")
    void lookOnEmptyTile() {
        var empty = start().withWorld(new WorldState(Map.of(), Map.of(), Set.of()));

        var accepted = assertInstanceOf(EngineResult.Accepted.class, run(empty, new GameCommand.Look()));

        assertEquals(EngineMessage.of("engine.visible.none"), accepted.messages().get(1));
    }

    @Test
    @DisplayName("E02-04 / E01-05: a direction without a connection is rejected and changes nothing")
    void rejectsMissingConnection() {
        assertRejected(run(start(), new GameCommand.Move(Direction.WEST)), RejectionCode.MOVE_BLOCKED);
    }

    @Test
    @DisplayName("E02-04: blocked and not walkable destinations are rejected as MOVE_BLOCKED")
    void rejectsBlockedAndNotWalkableDestinations() {
        WorldMap world = new WorldMap(
                List.of(new Tile("start", "Start.", true, false), new Tile("wall", "Wall.", false, false),
                        new Tile("door", "Door.", true, true)),
                List.of(new TileConnection("start", Direction.EAST, "wall"),
                        new TileConnection("start", Direction.SOUTH, "door")));
        var engine = new DefaultGameEngine(GameContent.builder(world, "start").build());
        var state = new GameState(PlayerState.startingAt("start"), new WorldState(Map.of(), Map.of(), Set.of()));

        assertRejected(engine.execute(new EngineRequest(state, new GameCommand.Move(Direction.EAST))),
                RejectionCode.MOVE_BLOCKED);
        assertRejected(engine.execute(new EngineRequest(state, new GameCommand.Move(Direction.SOUTH))),
                RejectionCode.MOVE_BLOCKED);
    }

    @Test
    @DisplayName("E02-04 / E10-04: a tile occupied by another player is rejected as TILE_OCCUPIED")
    void rejectsOccupiedDestination() {
        var state = start().withWorld(new WorldState(Map.of(), Map.of(), Set.of("classroom")));

        assertRejected(run(state, new GameCommand.Move(Direction.EAST)), RejectionCode.TILE_OCCUPIED);
    }

    @Test
    @DisplayName("E03-03 / E03-04 / E03-07: a locked way needs the key, without saying where the key is")
    void lockedWayNeedsKey() {
        assertRejected(run(start(), new GameCommand.Move(Direction.NORTH)), RejectionCode.LOCKED);

        var withKey = start().withPlayer(start().player().withInventory(Map.of("key", 1)));
        var accepted = assertInstanceOf(EngineResult.Accepted.class, run(withKey, new GameCommand.Move(Direction.NORTH)));
        assertEquals("storage", accepted.updatedState().player().tileKey());
    }

    @Test
    @DisplayName("E02-04: an unknown stored position is rejected as WORLD_ERROR for every command")
    void rejectsUnknownPosition() {
        var lost = TestWorld.at("missing");

        assertRejected(run(lost, new GameCommand.Look()), RejectionCode.WORLD_ERROR);
        assertRejected(run(lost, new GameCommand.Move(Direction.NORTH)), RejectionCode.WORLD_ERROR);
        assertRejected(run(lost, new GameCommand.Inventory()), RejectionCode.WORLD_ERROR);
    }

    @Test
    @DisplayName("E04-04 / E13-05 (engine part): view returns the current tile and all four neighbours")
    void viewDescribesCurrentTileAndNeighbours() {
        var view = TestWorld.ENGINE.view(start()).orElseThrow();

        assertEquals("hall", view.currentTile().key());
        assertEquals(List.of(Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST),
                view.surroundings().stream().map(DirectionalTile::direction).toList());
        assertEquals("classroom", view.surroundings().get(1).tile().orElseThrow().key());
        assertTrue(view.surroundings().get(3).tile().isEmpty());
        assertTrue(TestWorld.ENGINE.view(TestWorld.at("missing")).isEmpty());
    }

    @Test
    @DisplayName("NFR-05: states reject invalid values and copy their collections")
    void statesAreValidatedAndImmutable() {
        assertThrows(IllegalArgumentException.class, () -> PlayerState.startingAt(" "));
        assertThrows(IllegalArgumentException.class,
                () -> new PlayerState("hall", Map.of("chalk", 0), Map.of()));

        var inventory = new java.util.HashMap<>(Map.of("chalk", 1));
        var player = new PlayerState("hall", inventory, Map.of());
        inventory.put("key", 1);

        assertEquals(Map.of("chalk", 1), player.inventory());
    }

    static void assertRejected(EngineResult result, RejectionCode expected) {
        var rejected = assertInstanceOf(EngineResult.Rejected.class, result);
        assertEquals(expected, rejected.code());
        assertEquals(expected.messageKey(), rejected.messages().getFirst().key());
    }
}
