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
            for (String worldKey : store.findWorldKeys()) {
                service.initialize(worldKey);
            }
        };
    }
}
