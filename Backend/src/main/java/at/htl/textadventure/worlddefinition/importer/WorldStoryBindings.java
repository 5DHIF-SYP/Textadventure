package at.htl.textadventure.worlddefinition.importer;
import at.htl.textadventure.config.StoryIntegrationProperties;
import at.htl.textadventure.domain.Direction;
import at.htl.textadventure.persistence.RoomDefinition;
import java.util.*;
import static at.htl.textadventure.worlddefinition.importer.WorldContentValidator.require;

/** Campus compatibility for authored map definitions. */
public final class WorldStoryBindings {
    private WorldStoryBindings() { }

    public static ImportedWorld apply(ImportedWorld world, StoryIntegrationProperties settings) {
        return connectFloors(correctOfficeLabel(world), settings);
    }

    private static ImportedWorld correctOfficeLabel(ImportedWorld world) {
        if (!world.world().worldKey().equals("main-world")) return world;
        var rooms = world.rooms().stream().map(room -> {
            if (!room.roomKey().equals("wv") || !room.name().equals("WV")) return room;
            String description = room.description().equals("WV - WV") ? "WU - WU" : room.description();
            return new RoomDefinition(room.worldKey(), room.roomKey(), "WU", description);
        }).toList();
        return new ImportedWorld(world.world(), rooms, world.tiles(), world.connections(), world.gameTime(), world.entityRefs());
    }

    private static ImportedWorld connectFloors(ImportedWorld world,StoryIntegrationProperties settings) {
        var keys=world.tiles().stream().map(t -> t.tileKey()).collect(java.util.stream.Collectors.toSet());
        if(!keys.contains(settings.lowerLanding()) || !keys.contains(settings.upperLanding())) return world;
        var connections=new ArrayList<>(world.connections());
        for(var c:List.of(new ConnectionDefinition(settings.lowerLanding(),Direction.SOUTH,settings.upperLanding()),
                new ConnectionDefinition(settings.upperLanding(),Direction.NORTH,settings.lowerLanding()))) {
            var old=connections.stream().filter(e -> e.fromTileKey().equals(c.fromTileKey()) && e.direction()==c.direction()).findFirst();
            require(old.isEmpty() || old.get().equals(c),"Configured floor binding would overwrite an authored exit");
            if(old.isEmpty()) connections.add(c);
        }
        return new ImportedWorld(world.world(),world.rooms(),world.tiles(),connections,world.gameTime(),world.entityRefs());
    }
}
