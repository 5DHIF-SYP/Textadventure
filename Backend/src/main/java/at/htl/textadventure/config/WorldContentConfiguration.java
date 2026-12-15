package at.htl.textadventure.config;

import at.htl.textadventure.application.WorldDefinitionSync;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({WorldContentProperties.class,StoryIntegrationProperties.class})
public class WorldContentConfiguration {
    @Bean
    public WorldContentSource worldContentSource(WorldContentProperties properties, StoryIntegrationProperties settings) {
        return new WorldContentSource(properties, settings);
    }

    @Bean
    public ApplicationRunner worldContentImport(WorldContentSource source, WorldDefinitionSync synchronization) {
        return new ImportRunner(source, synchronization);
    }

    /** Definitions must be committed before the clock runner enumerates shared worlds. */
    private record ImportRunner(WorldContentSource source, WorldDefinitionSync synchronization)
            implements ApplicationRunner, Ordered {
        @Override
        public int getOrder() {
            return Ordered.HIGHEST_PRECEDENCE;
        }

        @Override
        public void run(ApplicationArguments arguments) {
            if (!source.configured()) {
                LoggerFactory.getLogger(WorldContentConfiguration.class).info("content.import_disabled");
                return;
            }
            long start = System.nanoTime();
            LoggerFactory.getLogger(WorldContentConfiguration.class).info("content.import_started");
            // Parse and validate the entire supported slice before beginning database writes.
            var loaded = source.load();
            var content = loaded.world();
            var gameplay = loaded.gameplay();
            synchronization.synchronizeGameplay(content, gameplay);
            LoggerFactory.getLogger(WorldContentConfiguration.class).info(
                    "content.import_completed rooms={} tiles={} connections={} items={} objects={} npcs={} dialogs={} recipes={} quests={} durationMs={}",
                    content.rooms().size(), content.tiles().size(), content.connections().size(), gameplay.items().size(),
                    gameplay.objects().size(), gameplay.npcs().size(), gameplay.dialogs().size(), gameplay.recipes().size(),
                    gameplay.quests().size(), java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start));
        }
    }
}
