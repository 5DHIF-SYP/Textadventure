package at.htl.textadventure.config;

import at.htl.textadventure.application.WorldDefinitionSync;
import at.htl.textadventure.worlddefinition.importer.WorldYamlLoader;
import at.htl.textadventure.worlddefinition.importer.GameplayYamlLoader;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(WorldContentProperties.class)
public class WorldContentConfiguration {
    @Bean
    public ApplicationRunner worldContentImport(WorldContentProperties properties, WorldDefinitionSync synchronization) {
        return new ImportRunner(properties, synchronization);
    }

    /** Definitions must be committed before the clock runner enumerates shared worlds. */
    private record ImportRunner(WorldContentProperties properties, WorldDefinitionSync synchronization)
            implements ApplicationRunner, Ordered {
        @Override
        public int getOrder() {
            return Ordered.HIGHEST_PRECEDENCE;
        }

        @Override
        public void run(ApplicationArguments arguments) {
            if (properties.path() == null) {
                LoggerFactory.getLogger(WorldContentConfiguration.class).info("content.import_disabled");
                return;
            }
            long start = System.nanoTime();
            LoggerFactory.getLogger(WorldContentConfiguration.class).info("content.import_started");
            // Parse and validate the entire supported slice before beginning database writes.
            var content = new WorldYamlLoader().load(properties.path());
            var gameplay = new GameplayYamlLoader().load(properties.path(), content);
            synchronization.synchronizeGameplay(content, gameplay);
            LoggerFactory.getLogger(WorldContentConfiguration.class).info(
                    "content.import_completed rooms={} tiles={} connections={} items={} objects={} npcs={} dialogs={} recipes={} quests={} durationMs={}",
                    content.rooms().size(), content.tiles().size(), content.connections().size(), gameplay.items().size(),
                    gameplay.objects().size(), gameplay.npcs().size(), gameplay.dialogs().size(), gameplay.recipes().size(),
                    gameplay.quests().size(), java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start));
        }
    }
}
