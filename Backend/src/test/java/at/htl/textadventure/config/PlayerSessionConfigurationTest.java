package at.htl.textadventure.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;

class PlayerSessionConfigurationTest {
    private final ApplicationContextRunner context = new ApplicationContextRunner()
            .withUserConfiguration(PlayerSessionConfiguration.class);

    @Test
    @DisplayName("E10-05: session configuration defaults to an absolute 30-day lifetime")
    void defaultsToThirtyDays() {
        context.run(application -> {
            assertThat(application).hasNotFailed();
            assertThat(application.getBean(PlayerSessionProperties.class).ttl()).isEqualTo(Duration.ofDays(30));
            assertThat(application).hasSingleBean(Clock.class);
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"PT24H", "1d"})
    @DisplayName("E10-05: Spring binds supported configurable session lifetimes")
    void bindsConfiguredLifetime(String value) {
        context.withPropertyValues("app.sessions.ttl=" + value).run(application -> {
            assertThat(application).hasNotFailed();
            assertThat(application.getBean(PlayerSessionProperties.class).ttl()).isEqualTo(Duration.ofDays(1));
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"0s", "-1s", "366d", "not-a-duration"})
    @DisplayName("NFR-05: invalid session lifetimes prevent startup")
    void rejectsInvalidLifetimeDuringStartup(String value) {
        context.withPropertyValues("app.sessions.ttl=" + value).run(application -> assertThat(application).hasFailed());
    }

    @Test
    @DisplayName("NFR-11: a supplied clock replaces the system clock")
    void allowsInjectingClock() {
        var fixed = Clock.fixed(Instant.parse("2026-11-25T12:00:00Z"), ZoneOffset.UTC);
        context.withBean(Clock.class, () -> fixed).run(application -> {
            assertThat(application).hasNotFailed();
            assertThat(application).hasSingleBean(Clock.class);
            assertThat(application.getBean(Clock.class)).isSameAs(fixed);
        });
    }
}
