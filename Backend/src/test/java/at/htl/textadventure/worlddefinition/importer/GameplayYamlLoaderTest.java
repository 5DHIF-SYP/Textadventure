package at.htl.textadventure.worlddefinition.importer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import static org.assertj.core.api.Assertions.*;

class GameplayYamlLoaderTest {
    @TempDir Path directory;
    private final Path source = at.htl.textadventure.support.TestContent.gameplay();
    @Test void e1205LoadsFixtureItemsNpcsDialogsRecipesAndQuests() {
        var world = new WorldYamlLoader().load(source);
        var defs = new GameplayYamlLoader().load(source,world);
        assertThat(defs.items()).hasSize(4);
        assertThat(defs.quests()).hasSize(1);
        assertThat(GameplayYamlLoader.content(defs,world).npc("teacher-01")).isPresent();
    }
    @Test void e1205OptionalFilesProduceEmptyDefinitionsForATileOnlyWorld() {
        var defs = new GameplayYamlLoader().load(directory,new WorldYamlLoader().load(source));
        assertThat(defs.items()).isEmpty();
        assertThat(defs.quests()).isEmpty();
    }
    @Test void e1802RejectsCurrencyRewardsRatherThanExecutingExcludedFeatures() throws Exception {
        Files.copy(source.resolve("quests.yaml"),directory.resolve("quests.yaml"));
        Files.writeString(directory.resolve("quests.yaml"),Files.readString(directory.resolve("quests.yaml"))
                .replace("rewards: []","rewards: [{type: CREDITS, amount: 50}]"));
        assertThatThrownBy(() -> new GameplayYamlLoader().load(directory,new WorldYamlLoader().load(source)))
                .isInstanceOf(ContentValidationException.class).hasMessageContaining("currencies");
    }
    @Test void nfr06RejectsWrongTypesDuplicateYamlAndMissingReferences() throws Exception {
        for (String invalid : new String[]{
                "schemaVersion: 1\nitems: [{key: bad, name: Bad, description: Bad, stackable: false, maxStack: 1, weight: '1'}]",
                "schemaVersion: 1\nitems: []\nitems: []",
                "schemaVersion: 1\nitems: [{key: bad, name: Bad, description: Bad, stackable: false, maxStack: 1, weight: 1, initialTileKey: missing}]"}) {
            Files.writeString(directory.resolve("items.yaml"), invalid);
            assertThatThrownBy(() -> new GameplayYamlLoader().load(directory,new WorldYamlLoader().load(source)))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }
}
