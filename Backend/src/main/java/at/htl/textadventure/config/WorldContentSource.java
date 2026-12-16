package at.htl.textadventure.config;

import at.htl.textadventure.worlddefinition.GameplayDefinitions;
import at.htl.textadventure.worlddefinition.importer.GameplayYamlLoader;
import at.htl.textadventure.worlddefinition.importer.ImportedWorld;
import at.htl.textadventure.worlddefinition.importer.WorldStoryBindings;
import at.htl.textadventure.worlddefinition.importer.WorldYamlLoader;

public record WorldContentSource(WorldContentProperties properties, StoryIntegrationProperties settings) {
    public boolean configured() {
        return properties.path() != null;
    }

    public Content load() {
        var world = WorldStoryBindings.connectFloors(new WorldYamlLoader().load(properties.path()), settings);
        return new Content(world, new GameplayYamlLoader(settings).load(properties.path(), world));
    }

    public record Content(ImportedWorld world, GameplayDefinitions gameplay) { }
}
