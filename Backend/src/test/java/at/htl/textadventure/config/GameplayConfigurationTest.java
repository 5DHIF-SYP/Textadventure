package at.htl.textadventure.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.util.Random;
import java.util.random.RandomGenerator;

import static org.assertj.core.api.Assertions.assertThat;

class GameplayConfigurationTest {
    private final ApplicationContextRunner context = new ApplicationContextRunner()
            .withUserConfiguration(GameplayConfiguration.class);

    @Test
    @DisplayName("E07-02 / E15-01: the default generator is available in the release JRE")
    void defaultsToGeneratorFromJavaBase() {
        context.run(application -> {
            assertThat(application).hasSingleBean(RandomGenerator.class);
            assertThat(application.getBean(RandomGenerator.class)).isExactlyInstanceOf(Random.class);
        });
    }

    @Test
    @DisplayName("E07-04 / NFR-11: a seeded generator can replace the default")
    void permitsInjectedGenerator() {
        RandomGenerator seeded = new Random(42);
        context.withBean(RandomGenerator.class, () -> seeded).run(application -> {
            assertThat(application).hasSingleBean(RandomGenerator.class);
            assertThat(application.getBean(RandomGenerator.class)).isSameAs(seeded);
        });
    }
}
