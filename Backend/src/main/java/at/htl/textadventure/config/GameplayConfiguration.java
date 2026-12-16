package at.htl.textadventure.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Random;
import java.util.random.RandomGenerator;

@Configuration(proxyBeanMethods = false)
public class GameplayConfiguration {
    @Bean
    @ConditionalOnMissingBean(RandomGenerator.class)
    public RandomGenerator gameRandom() {
        // The release JRE omits jdk.random. Random is available from java.base.
        return new Random();
    }
}
