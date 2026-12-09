package at.htl.textadventure.worlddefinition.importer;

import at.htl.textadventure.support.TestContent;
import at.htl.textadventure.worlddefinition.ItemDefinition;
import at.htl.textadventure.worlddefinition.RecipeDefinition;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/** Validate the production source independently of the fixed gameplay test scenarios. */
class AuthoredContentTest {
    static final Path SOURCE = Path.of("../Story/content-yaml");

    @Test
    @DisplayName("E12-05/NFR-08: the actual authored supported slice has valid references and builds engine content")
    void authoredDefinitionsAreValid() {
        var world = new WorldYamlLoader().load(SOURCE);
        var definitions = new GameplayYamlLoader().load(SOURCE, world);
        var content = GameplayYamlLoader.content(definitions, world);
        assertThat(content.world().tile(world.world().startTileKey())).isPresent();
    }

    @Test
    @DisplayName("E11-01/E12-05: published item and recipe keys survive story additions")
    void authoredContentRetainsPublishedKeys() {
        var publishedWorld = new WorldYamlLoader().load(TestContent.gameplay());
        var published = new GameplayYamlLoader().load(TestContent.gameplay(), publishedWorld);
        var world = new WorldYamlLoader().load(SOURCE);
        var current = new GameplayYamlLoader().load(SOURCE, world);
        assertThat(current.items()).extracting(ItemDefinition::key)
                .containsAll(published.items().stream().map(ItemDefinition::key).toList());
        assertThat(current.recipes()).extracting(RecipeDefinition::key)
                .containsAll(published.recipes().stream().map(RecipeDefinition::key).toList());
    }
}
