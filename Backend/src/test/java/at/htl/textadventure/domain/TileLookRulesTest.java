package at.htl.textadventure.domain;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TileLookRulesTest {

    private final TileLookRules rules = new TileLookRules();

    @Test
    @DisplayName("E04-04 / E13-05: returns current tile and all four directional neighbors")
    void describesCurrentTileAndNeighbors() {
        Tile current = new Tile("center", "A quiet hall.", true, false);
        Tile north = new Tile("north", "A classroom lies north.", true, false);
        Tile east = new Tile("east", "A corridor lies east.", true, false);
        WorldMap world = new WorldMap(
                List.of(current, north, east),
                List.of(
                        new TileConnection("center", Direction.NORTH, "north"),
                        new TileConnection("center", Direction.EAST, "east")));

        var view = rules.look(world, "center").orElseThrow();

        assertEquals(current, view.currentTile());
        assertEquals(List.of(Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST),
                view.surroundings().stream().map(DirectionalTile::direction).toList());
        assertEquals(Optional.of(north), view.surroundings().get(0).tile());
        assertEquals(Optional.of(east), view.surroundings().get(1).tile());
        assertTrue(view.surroundings().get(2).tile().isEmpty());
        assertTrue(view.surroundings().get(3).tile().isEmpty());
    }

    @Test
    @DisplayName("E04-04: unknown current tile produces no view")
    void returnsEmptyForUnknownCurrentTile() {
        WorldMap world = new WorldMap(List.of(new Tile("center", "A quiet hall.", true, false)), List.of());

        assertTrue(rules.look(world, "missing").isEmpty());
    }

    @Test
    @DisplayName("E04-04: a connection to a missing tile is not exposed as a visible neighbor")
    void omitsUndefinedNeighborTile() {
        WorldMap world = new WorldMap(
                List.of(new Tile("center", "A quiet hall.", true, false)),
                List.of(new TileConnection("center", Direction.NORTH, "undefined")));

        var view = rules.look(world, "center").orElseThrow();

        assertTrue(view.surroundings().get(0).tile().isEmpty());
    }
}
