package at.htl.textadventure.worlddefinition.importer;

import at.htl.textadventure.persistence.RoomDefinition;
import at.htl.textadventure.persistence.TileDefinition;
import at.htl.textadventure.persistence.WorldDefinition;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Only the supported world/room/tile/connection definition slice, with no runtime state. */
public record ImportedWorld(WorldDefinition world, List<RoomDefinition> rooms, List<TileDefinition> tiles,
                            List<ConnectionDefinition> connections, Optional<GameTimeDefinition> gameTime, java.util.Map<String,List<String>> entityRefs) {
    public ImportedWorld(WorldDefinition world,List<RoomDefinition> rooms,List<TileDefinition> tiles,List<ConnectionDefinition> connections,Optional<GameTimeDefinition> time) { this(world,rooms,tiles,connections,time,java.util.Map.of()); }
    public ImportedWorld {
        Objects.requireNonNull(world);
        rooms = List.copyOf(rooms);
        tiles = List.copyOf(tiles);
        connections = List.copyOf(connections);
        Objects.requireNonNull(gameTime);
        entityRefs=entityRefs==null?java.util.Map.of():java.util.Map.copyOf(entityRefs);
    }
}
