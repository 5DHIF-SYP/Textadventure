package at.htl.textadventure.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MovementRulesTest {

    private final MovementRules rules = new MovementRules();

    @ParameterizedTest
    @EnumSource(Direction.class)
    @DisplayName("E02-01–E02-05: moves exactly one tile along each connected cardinal direction")
    void movesAlongEachCardinalDirection(Direction direction) {
        Tile destination = tile("destination", true, false);
        WorldMap world = world(destination, new TileConnection("start", direction, destination.key()));

        var result = rules.move(world, "start", direction, Set.of());

        assertEquals(MovementResult.Outcome.MOVED, result.outcome());
        assertEquals(destination, result.destination().orElseThrow());
    }

    @Test
    @DisplayName("E02-04: rejects a move when the current tile is missing")
    void rejectsMissingCurrentTile() {
        var result = rules.move(world(), "missing", Direction.NORTH, Set.of());

        assertRejected(result, MovementResult.Outcome.CURRENT_TILE_MISSING);
    }

    @Test
    @DisplayName("E02-04: rejects a direction without a tile connection")
    void rejectsMissingConnection() {
        var result = rules.move(world(), "start", Direction.NORTH, Set.of());

        assertRejected(result, MovementResult.Outcome.NO_CONNECTION);
    }

    @Test
    @DisplayName("E02-04: rejects a connection whose destination definition is missing")
    void rejectsMissingDestinationTile() {
        WorldMap world = world(new TileConnection("start", Direction.NORTH, "missing"));

        var result = rules.move(world, "start", Direction.NORTH, Set.of());

        assertRejected(result, MovementResult.Outcome.DESTINATION_TILE_MISSING);
    }

    @Test
    @DisplayName("E02-04: rejects a destination tile that is not walkable")
    void rejectsNonWalkableDestination() {
        Tile destination = tile("destination", false, false);
        WorldMap world = world(destination, new TileConnection("start", Direction.EAST, destination.key()));

        var result = rules.move(world, "start", Direction.EAST, Set.of());

        assertRejected(result, MovementResult.Outcome.DESTINATION_NOT_WALKABLE);
    }

    @Test
    @DisplayName("E02-04: rejects a blocked destination without returning a new position")
    void rejectsBlockedDestination() {
        Tile destination = tile("destination", true, true);
        WorldMap world = world(destination, new TileConnection("start", Direction.EAST, destination.key()));

        var result = rules.move(world, "start", Direction.EAST, Set.of());

        assertRejected(result, MovementResult.Outcome.DESTINATION_BLOCKED);
    }

    @Test
    @DisplayName("E02-04: rejects an explicit non-player collision obstacle")
    void rejectsNonPlayerCollisionWithoutChangingObstacles() {
        Tile destination = tile("destination", true, false);
        WorldMap world = world(destination, new TileConnection("start", Direction.EAST, destination.key()));
        Set<String> occupied = Set.of("destination");

        var result = rules.move(world, "start", Direction.EAST, occupied);

        assertRejected(result, MovementResult.Outcome.COLLISION);
        assertEquals(Set.of("destination"), occupied);
    }

    private static void assertRejected(MovementResult result, MovementResult.Outcome expectedOutcome) {
        assertEquals(expectedOutcome, result.outcome());
        assertTrue(result.destination().isEmpty());
    }

    private static Tile tile(String key, boolean walkable, boolean blocked) {
        return new Tile(key, key + " description", walkable, blocked);
    }

    private static WorldMap world() {
        return new WorldMap(List.of(tile("start", true, false)), List.of());
    }

    private static WorldMap world(Tile destination, TileConnection connection) {
        return new WorldMap(List.of(tile("start", true, false), destination), List.of(connection));
    }

    private static WorldMap world(TileConnection connection) {
        return new WorldMap(List.of(tile("start", true, false)), List.of(connection));
    }
}
