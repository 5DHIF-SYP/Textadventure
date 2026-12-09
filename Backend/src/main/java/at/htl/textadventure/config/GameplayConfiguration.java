package at.htl.textadventure.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import java.util.random.RandomGenerator;

@Configuration(proxyBeanMethods=false)
public class GameplayConfiguration {
    @Bean @ConditionalOnMissingBean(RandomGenerator.class)
    public RandomGenerator gameRandom() { return RandomGenerator.getDefault(); }
}
