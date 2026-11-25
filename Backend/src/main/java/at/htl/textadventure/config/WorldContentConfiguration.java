package at.htl.textadventure.config;

import at.htl.textadventure.application.WorldDefinitionSync;
import at.htl.textadventure.worlddefinition.importer.WorldYamlLoader;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(WorldContentProperties.class)
public class WorldContentConfiguration {
    @Bean
    public ApplicationRunner worldContentImport(WorldContentProperties properties, WorldDefinitionSync synchronization) {
        return arguments -> {
            if (properties.path() == null) {
                return;
            }
            // Parse and validate the entire supported slice before beginning database writes.
            var content = new WorldYamlLoader().load(properties.path());
            synchronization.synchronize(content);
            LoggerFactory.getLogger(WorldContentConfiguration.class).info(
                    "World definitions synchronized: {} rooms, {} tiles, {} directed connections",
                    content.rooms().size(), content.tiles().size(), content.connections().size());
        };
    }
}
