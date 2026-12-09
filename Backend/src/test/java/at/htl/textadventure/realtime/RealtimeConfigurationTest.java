package at.htl.textadventure.realtime;

import at.htl.textadventure.config.RealtimeProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.core.env.SystemEnvironmentPropertySource;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class RealtimeConfigurationTest {
    private final ApplicationContextRunner context = new ApplicationContextRunner().withUserConfiguration(Fixture.class);

    @TestConfiguration(proxyBeanMethods = false)
    @EnableConfigurationProperties(RealtimeProperties.class)
    static class Fixture { }

    @Test void defaultsAndDocumentedEnvironmentOverrideBind() {
        context.run(app -> assertThat(app.getBean(RealtimeProperties.class)).isEqualTo(
                new RealtimeProperties(Duration.ofSeconds(15), Duration.ofSeconds(60), 128, 3, 32)));
        context.withInitializer(app -> app.getEnvironment().getPropertySources().addFirst(
                new SystemEnvironmentPropertySource("systemEnvironment", Map.of("APP_REALTIME_MAXCONNECTIONS", "64"))))
                .run(app -> assertThat(app.getBean(RealtimeProperties.class).maxConnections()).isEqualTo(64));
    }

    @ParameterizedTest
    @ValueSource(strings = {"heartbeat-interval=0s", "heartbeat-interval=61s", "heartbeat-interval=invalid",
            "max-connection-age=15s", "max-connection-age=11m", "max-connections=0", "max-connections=513",
            "max-connections-per-player=0", "max-connections-per-player=17", "pending-messages=0", "pending-messages=257"})
    void invalidSettingsFailStartup(String property) {
        context.withPropertyValues("app.realtime." + property).run(app -> assertThat(app).hasFailed());
    }
}
