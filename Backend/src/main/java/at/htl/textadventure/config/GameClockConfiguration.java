package at.htl.textadventure.config;

import at.htl.textadventure.time.GameClockService;
import at.htl.textadventure.time.GameClockStore;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(GameClockProperties.class)
public class GameClockConfiguration {
    @Bean
    @ConditionalOnProperty(prefix = "game.clock", name = "initialize-on-startup", havingValue = "true", matchIfMissing = true)
    public ApplicationRunner initializeGameClocks(GameClockService service, GameClockStore store) {
        return arguments -> {
            var worlds = store.findWorldKeys();
            for (String worldKey : worlds) {
                service.initialize(worldKey);
            }
            org.slf4j.LoggerFactory.getLogger(GameClockConfiguration.class).info("clock.initialization_completed worlds={}", worlds.size());
        };
    }
}
