package at.htl.textadventure.time;

import at.htl.textadventure.config.GameClockConfiguration;
import at.htl.textadventure.config.GameClockProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class GameClockContentContractTest {
    @Test
    @DisplayName("E08-02: authored clock settings match the exact 20-minute backend defaults")
    void authoredClockMatchesBackendDefaultsWithoutBecomingARuntimeImport() throws Exception {
        var options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        var yaml = new Yaml(new SafeConstructor(options));
        Path directory = Path.of(System.getProperty("basedir", "."), "..", "Story", "content-yaml");
        Map<?, ?> world;
        try (var input = Files.newInputStream(directory.resolve("world.yaml"))) {
            world = yaml.load(input);
        }
        assertThat(world.get("schemaVersion")).isEqualTo(2);
        Map<?, ?> gameTime = (Map<?, ?>) world.get("gameTime");
        assertThat(gameTime.keySet()).isEqualTo(Set.of("startDateTime", "realSecondsPerGameDay", "scaleVersion"));
        assertThat(gameTime.get("realSecondsPerGameDay")).isEqualTo(1200);
        assertThat(gameTime.get("scaleVersion")).isEqualTo(1);
        new ApplicationContextRunner().withUserConfiguration(GameClockConfiguration.class)
                .withPropertyValues("game.clock.initialize-on-startup=false")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    var defaults = context.getBean(GameClockProperties.class);
                    assertThat(defaults.realDayDuration()).isEqualTo(Duration.ofSeconds(((Number) gameTime.get("realSecondsPerGameDay")).longValue()));
                    assertThat(defaults.startDateTime()).isEqualTo(LocalDateTime.parse((String) gameTime.get("startDateTime")));
                    assertThat(defaults.scaleVersion()).isEqualTo(((Number) gameTime.get("scaleVersion")).longValue());
                });
        try (var paths = Files.list(directory)) {
            for (Path file : paths.filter(path -> path.toString().endsWith(".yaml") && !path.getFileName().toString().equals("world.yaml")).toList()) {
                try (var input = Files.newInputStream(file)) {
                    Map<?, ?> definition = yaml.load(input);
                    assertThat(definition.get("schemaVersion")).as("unchanged schema of %s", file.getFileName()).isEqualTo(1);
                }
            }
        }
    }
}
