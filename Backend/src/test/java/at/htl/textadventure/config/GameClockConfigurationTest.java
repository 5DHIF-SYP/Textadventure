package at.htl.textadventure.config;

import at.htl.textadventure.time.GameClockService;
import at.htl.textadventure.time.GameClockStore;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.MapPropertySource;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class GameClockConfigurationTest {
    private final GameClockService service = mock(GameClockService.class);
    private final GameClockStore store = mock(GameClockStore.class);
    private final ApplicationContextRunner context = new ApplicationContextRunner()
            .withUserConfiguration(GameClockConfiguration.class, PlayerSessionConfiguration.class)
            .withBean(GameClockService.class, () -> service)
            .withBean(GameClockStore.class, () -> store);

    @Test
    @DisplayName("E08-01/E08-02: default scale is twenty real minutes per game day with an authored calendar origin")
    void bindsTheAgreedDefaults() {
        context.run(application -> {
            assertThat(application).hasNotFailed();
            assertThat(application.getBean(GameClockProperties.class)).isEqualTo(new GameClockProperties(
                    Duration.ofMinutes(20), LocalDateTime.parse("2000-09-01T08:00:00"), 1));
            assertThat(application).hasSingleBean(Clock.class);
            assertThat(application).hasSingleBean(ApplicationRunner.class);
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"PT40M", "40m"})
    @DisplayName("E08-02: Spring binds a configured game-day duration, calendar origin and scale version")
    void bindsExplicitClockSettings(String duration) {
        context.withPropertyValues("game.clock.real-day-duration=" + duration,
                        "game.clock.start-date-time=2001-02-03T04:05:06.123456", "game.clock.scale-version=3")
                .run(application -> {
                    assertThat(application).hasNotFailed();
                    assertThat(application.getBean(GameClockProperties.class)).isEqualTo(new GameClockProperties(
                            Duration.ofMinutes(40), LocalDateTime.parse("2001-02-03T04:05:06.123456"), 3));
                });
    }

    @Test
    @DisplayName("E08-02/E15-03: actual application properties expand the documented deployment aliases")
    void applicationPropertiesBindEnvironmentAliases() {
        withApplicationPropertiesAndAliases().run(application -> {
            assertThat(application).hasNotFailed();
            assertThat(application.getEnvironment().getProperty("spring.application.name"))
                    .isEqualTo("textadventure-backend");
            assertThat(application.getBean(GameClockProperties.class)).isEqualTo(new GameClockProperties(
                    Duration.ofMinutes(10), LocalDateTime.parse("2001-02-03T04:05:06.123456"), 2));
        });
    }

    @Test
    @DisplayName("E08-02/E15-03: an explicit Spring duration overrides both the deployment alias and default")
    void explicitPropertyOverridesEnvironmentAliasAndDefault() {
        withApplicationPropertiesAndAliases().withPropertyValues("game.clock.real-day-duration=PT5M")
                .run(application -> {
                    assertThat(application).hasNotFailed();
                    assertThat(application.getBean(GameClockProperties.class)).isEqualTo(new GameClockProperties(
                            Duration.ofMinutes(5), LocalDateTime.parse("2001-02-03T04:05:06.123456"), 2));
                });
    }

    private ApplicationContextRunner withApplicationPropertiesAndAliases() {
        return context.withInitializer(application -> {
            application.getEnvironment().getPropertySources().addLast(new MapPropertySource("clockEnvironmentAliases",
                    Map.<String, Object>of("GAME_CLOCK_REAL_DAY_DURATION", "PT10M",
                            "GAME_CLOCK_START_DATE_TIME", "2001-02-03T04:05:06.123456",
                            "GAME_CLOCK_SCALE_VERSION", "2")));
            new ConfigDataApplicationContextInitializer().initialize(application);
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"1s", "365d", "PT1.000000001S"})
    @DisplayName("E08-02: configured duration accepts the supported bounds and fractional nanoseconds")
    void acceptsSupportedDurationBoundsAndPrecision(String duration) {
        context.withPropertyValues("game.clock.real-day-duration=" + duration)
                .run(application -> assertThat(application).hasNotFailed());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0s", "-1s", "PT0.999999999S", "366d", "not-a-duration"})
    @DisplayName("E08-02/NFR-05: invalid game-time scaling prevents startup")
    void rejectsInvalidDurations(String duration) {
        context.withPropertyValues("game.clock.real-day-duration=" + duration)
                .run(application -> assertThat(application).hasFailed());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "not-a-version", "9223372036854775808"})
    @DisplayName("E08-05/NFR-05: scale versions must be positive supported integers")
    void rejectsInvalidScaleVersions(String version) {
        context.withPropertyValues("game.clock.scale-version=" + version)
                .run(application -> assertThat(application).hasFailed());
    }

    @ParameterizedTest
    @ValueSource(strings = {"not-a-date", "2000-02-30T08:00:00", "2000-09-01T08:00:00.000000001"})
    @DisplayName("E08-01/E08-05: invalid or submicrosecond calendar origins prevent startup")
    void rejectsInvalidCalendarOrigins(String epoch) {
        context.withPropertyValues("game.clock.start-date-time=" + epoch)
                .run(application -> assertThat(application).hasFailed());
    }

    @Test
    @DisplayName("E08-09/NFR-11: game and session services share an explicitly injectable real clock")
    void reusesAnExistingInjectedClock() {
        var fixed = Clock.fixed(Instant.parse("2026-11-25T12:00:00Z"), ZoneOffset.UTC);
        context.withBean(Clock.class, () -> fixed).run(application -> {
            assertThat(application).hasNotFailed();
            assertThat(application).hasSingleBean(Clock.class);
            assertThat(application.getBean(Clock.class)).isSameAs(fixed);
        });
    }

    @Test
    @DisplayName("E08-05: startup initializes only the existing world keys supplied by persistence")
    void startupInitializesEveryExistingWorld() {
        when(store.findWorldKeys()).thenReturn(List.of("main-world", "second-world"));
        context.run(application -> {
            assertThat(application).hasNotFailed();
            application.getBean(ApplicationRunner.class).run(new DefaultApplicationArguments());
            verify(store).findWorldKeys();
            verify(service).initialize("main-world");
            verify(service).initialize("second-world");
            verifyNoMoreInteractions(store, service);
        });
    }

    @Test
    @DisplayName("E08-03: fresh startup without a shared world cannot create a clock or seed a fake world")
    void startupWithNoWorldDoesNothing() {
        when(store.findWorldKeys()).thenReturn(List.of());
        context.run(application -> {
            assertThat(application).hasNotFailed();
            application.getBean(ApplicationRunner.class).run(new DefaultApplicationArguments());
            verify(store).findWorldKeys();
            verifyNoInteractions(service);
            verifyNoMoreInteractions(store);
        });
    }

    @Test
    @DisplayName("E08-09: test fixtures can explicitly disable clock initialization")
    void supportsExplicitInitializerDisable() {
        context.withPropertyValues("game.clock.initialize-on-startup=false").run(application -> {
            assertThat(application).hasNotFailed();
            assertThat(application).doesNotHaveBean(ApplicationRunner.class);
            verifyNoInteractions(store, service);
        });
    }
}
