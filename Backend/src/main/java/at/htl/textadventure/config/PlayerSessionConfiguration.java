package at.htl.textadventure.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(PlayerSessionProperties.class)
public class PlayerSessionConfiguration {
    @Bean
    @ConditionalOnMissingBean(Clock.class)
    public Clock playerSessionClock() {
        return Clock.systemUTC();
    }
}
