package at.htl.textadventure.worlddefinition.importer;
import at.htl.textadventure.config.StoryIntegrationProperties;
import at.htl.textadventure.domain.Direction;
import java.util.*;
import static at.htl.textadventure.worlddefinition.importer.WorldContentValidator.require;

/** Explicit configurable linkage for the two unlinked floor grids; no source file mutations. */
public final class WorldStoryBindings {
    private WorldStoryBindings() { }
    public static ImportedWorld connectFloors(ImportedWorld world,StoryIntegrationProperties settings) {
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
