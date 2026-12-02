package at.htl.textadventure.persistence;

import at.htl.textadventure.TextadventureApplication;
import at.htl.textadventure.time.GameClockAnchor;
import at.htl.textadventure.time.GameClockService;
import at.htl.textadventure.time.GameClockStore;
import at.htl.textadventure.time.GameTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Testcontainers
class JdbcGameClockStoreTest {
    @Container
    private final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    private static final Instant REFERENCE = Instant.parse("2026-01-01T12:00:00.123456Z");
    private static final LocalDateTime START = LocalDateTime.parse("2000-09-01T08:00:00");
    private static final Duration REAL_DAY = Duration.ofMinutes(20);

    @Test
    @DisplayName("E08-05/E08-09: durable anchors preserve UTC, nanosecond elapsed time and the calendar epoch")
    void roundTripsAnchorAndRequiresWriteTransaction() {
        try (var context = startApplication(new MutableClock(REFERENCE), Map.of())) {
            String key = createWorld(context);
            var store = context.getBean(GameClockStore.class);
            var anchor = new GameClockAnchor(key, REFERENCE, Duration.ofSeconds(42, 123456789),
                    START.plusNanos(123456000), REAL_DAY, 1);
            assertThat(store.findWorldKeys()).containsExactly(key);
            assertThat(store.find(key)).isEmpty();
            assertThat(store.find("missing-world")).isEmpty();
            assertThatThrownBy(() -> store.insert(anchor)).isInstanceOf(IllegalTransactionStateException.class);
            transaction(context).executeWithoutResult(status -> store.insert(anchor));
            assertThat(store.find(key)).contains(anchor);
            assertThatThrownBy(() -> store.replace(anchor, 1)).isInstanceOf(IllegalTransactionStateException.class);
            assertThatThrownBy(() -> transaction(context).executeWithoutResult(status -> store.insert(anchor)))
                    .isInstanceOf(DataIntegrityViolationException.class);
            assertThat(store.find(key)).contains(anchor);
        }
    }

    @Test
    @DisplayName("E08-05/E11-04: scale replacements require the expected version and preserve the calendar epoch")
    void replacementRejectsStaleVersionsAndEpochChanges() {
        try (var context = startApplication(new MutableClock(REFERENCE), Map.of())) {
            String key = createWorld(context);
            var store = context.getBean(GameClockStore.class);
            var initial = new GameClockAnchor(key, REFERENCE, Duration.ZERO, START, REAL_DAY, 1);
            var replacement = new GameClockAnchor(key, REFERENCE.plusSeconds(10), Duration.ofMinutes(12),
                    START, Duration.ofMinutes(10), 2);
            transaction(context).executeWithoutResult(status -> store.insert(initial));
            transaction(context).executeWithoutResult(status -> store.replace(replacement, 1));
            assertThat(store.find(key)).contains(replacement);
            var next = new GameClockAnchor(key, REFERENCE.plusSeconds(20), Duration.ofMinutes(36),
                    START, Duration.ofMinutes(5), 3);
            assertThatThrownBy(() -> transaction(context).executeWithoutResult(status -> store.replace(next, 1)))
                    .isInstanceOf(OptimisticLockingFailureException.class);
            var wrongEpoch = new GameClockAnchor(key, next.referenceInstant(), next.baseElapsed(),
                    START.plusDays(1), next.realDayDuration(), 3);
            assertThatThrownBy(() -> transaction(context).executeWithoutResult(status -> store.replace(wrongEpoch, 2)))
                    .isInstanceOf(OptimisticLockingFailureException.class);
            assertThatThrownBy(() -> transaction(context).executeWithoutResult(status -> store.replace(replacement, 2)))
                    .isInstanceOf(IllegalArgumentException.class);
            assertThat(store.find(key)).contains(replacement);
        }
    }

    @Test
    @DisplayName("E08-02/E08-05: PostgreSQL rejects invalid clock anchors independently of Java validation")
    void databaseEnforcesAnchorConstraints() {
        try (var context = startApplication(new MutableClock(REFERENCE), Map.of())) {
            String key = createWorld(context);
            var jdbc = context.getBean(JdbcTemplate.class);
            var store = context.getBean(GameClockStore.class);
            for (String invalid : new String[]{"negative-seconds", "negative-nanos", "overflow-nanos",
                    "zero-version", "short-day", "long-day", "missing-world", "infinite-reference", "infinite-epoch"}) {
                String selectedKey = invalid.equals("missing-world") ? "missing" : key;
                long seconds = invalid.equals("negative-seconds") ? -1 : 0;
                int nanos = switch (invalid) {
                    case "negative-nanos" -> -1;
                    case "overflow-nanos" -> 1000000000;
                    default -> 0;
                };
                long realDayNanos = switch (invalid) {
                    case "short-day" -> 999999999;
                    case "long-day" -> Duration.ofDays(365).toNanos() + 1;
                    default -> REAL_DAY.toNanos();
                };
                long version = invalid.equals("zero-version") ? 0 : 1;
                String reference = invalid.equals("infinite-reference") ? "infinity" : REFERENCE.toString();
                String epoch = invalid.equals("infinite-epoch") ? "infinity" : START.toString();
                assertThatThrownBy(() -> transaction(context).executeWithoutResult(status -> jdbc.update("""
                        INSERT INTO world_clock (world_key, reference_instant, base_elapsed_seconds,
                                base_elapsed_nanos, start_date_time, real_day_nanos, scale_version)
                        VALUES (?, CAST(? AS timestamptz), ?, ?, CAST(? AS timestamp), ?, ?)
                        """, selectedKey, reference, seconds, nanos, epoch, realDayNanos, version)))
                        .as(invalid).isInstanceOf(DataIntegrityViolationException.class);
                assertThat(store.find(key)).isEmpty();
            }
        }
    }

    @Test
    @DisplayName("E08-01/E08-03/E08-05/E08-09: time advances through inactivity/restart without updating its anchor")
    void restartCountsDowntimeAndReadsNeverWrite() {
        var clock = new MutableClock(REFERENCE);
        String key;
        GameClockAnchor original;
        String originalTupleVersion;
        try (var context = startApplication(clock, Map.of())) {
            key = createWorld(context);
            var service = context.getBean(GameClockService.class);
            assertThat(service.initialize(key))
                    .isEqualTo(new GameTime(START.toLocalDate(), START.toLocalTime(), 1, Duration.ZERO, 1));
            original = context.getBean(GameClockStore.class).find(key).orElseThrow();
            originalTupleVersion = tupleVersion(context, key);
            clock.advance(REAL_DAY);
            assertThat(service.current(key)).isEqualTo(new GameTime(START.toLocalDate().plusDays(1),
                    START.toLocalTime(), 2, Duration.ofDays(1), 1));
            clock.advance(Duration.ofSeconds(30));
            assertThat(service.current(key).elapsed()).isEqualTo(Duration.ofDays(1).plusMinutes(36));
            service.initialize(key);
            assertThat(context.getBean(GameClockStore.class).find(key)).contains(original);
            assertThat(tupleVersion(context, key)).isEqualTo(originalTupleVersion);
        }

        clock.advance(Duration.ofSeconds(90));
        try (var context = startApplication(clock, Map.of())) {
            assertThat(context.getBean(GameClockService.class).current(key))
                    .isEqualTo(new GameTime(START.toLocalDate().plusDays(1), LocalTime.of(10, 24), 2,
                            Duration.ofMinutes(22).multipliedBy(72), 1));
            assertThat(context.getBean(GameClockStore.class).find(key)).contains(original);
            assertThat(tupleVersion(context, key)).isEqualTo(originalTupleVersion);
        }
    }

    @Test
    @DisplayName("E08-02/E08-05: a versioned rate change counts downtime at the old rate and survives another restart")
    void versionedScaleTransitionPreservesTimeAcrossRestarts() {
        var clock = new MutableClock(REFERENCE);
        var changedScale = Map.of("game.clock.real-day-duration", "10m", "game.clock.scale-version", "2");
        String key;
        try (var context = startApplication(clock, Map.of())) {
            key = createWorld(context);
            context.getBean(GameClockService.class).initialize(key);
            clock.advance(Duration.ofMinutes(1));
            assertThat(context.getBean(GameClockService.class).current(key).elapsed()).isEqualTo(Duration.ofMinutes(72));
        }

        clock.advance(Duration.ofMinutes(2));
        GameClockAnchor rebased;
        try (var context = startApplication(clock, changedScale)) {
            var service = context.getBean(GameClockService.class);
            assertThat(service.current(key).elapsed()).isEqualTo(Duration.ofMinutes(216));
            rebased = context.getBean(GameClockStore.class).find(key).orElseThrow();
            assertThat(rebased).isEqualTo(new GameClockAnchor(key, clock.instant(), Duration.ofMinutes(216),
                    START, Duration.ofMinutes(10), 2));
            clock.advance(Duration.ofMinutes(1));
            assertThat(service.current(key).elapsed()).isEqualTo(Duration.ofHours(6));
        }

        assertThatThrownBy(() -> startApplication(clock, Map.of()))
                .hasStackTraceContaining("scale version cannot decrease");
        try (var context = startApplication(clock, changedScale)) {
            assertThat(context.getBean(GameClockStore.class).find(key)).contains(rebased);
            assertThat(context.getBean(GameClockService.class).current(key))
                    .isEqualTo(new GameTime(START.toLocalDate(), LocalTime.of(14, 0), 1, Duration.ofHours(6), 2));
        }
    }

    @Test
    @DisplayName("E08-02/E08-05: incompatible startup settings or real time never reset the persisted clock")
    void invalidStartupConfigurationPreservesAnchor() {
        var clock = new MutableClock(REFERENCE);
        String key;
        GameClockAnchor original;
        try (var context = startApplication(clock, Map.of())) {
            key = createWorld(context);
            context.getBean(GameClockService.class).initialize(key);
            original = context.getBean(GameClockStore.class).find(key).orElseThrow();
        }
        assertThatThrownBy(() -> startApplication(clock, Map.of("game.clock.real-day-duration", "10m")))
                .hasStackTraceContaining("without increasing game.clock.scale-version");
        assertThatThrownBy(() -> startApplication(clock,
                Map.of("game.clock.start-date-time", START.plusDays(1).toString())))
                .hasStackTraceContaining("calendar origin differs");
        assertThatThrownBy(() -> startApplication(Clock.fixed(REFERENCE.minusSeconds(1), ZoneOffset.UTC), Map.of()))
                .hasStackTraceContaining("precedes the persisted game clock reference");
        try (var context = startApplication(clock, Map.of())) {
            assertThat(context.getBean(GameClockStore.class).find(key)).contains(original);
            assertThat(context.getBean(GameClockService.class).current(key).elapsed()).isEqualTo(Duration.ZERO);
        }
    }

    @Test
    @DisplayName("E08-05/E11-04: concurrent initialization creates exactly one persisted clock anchor")
    void concurrentInitializationIsIdempotent() throws Exception {
        try (var context = startApplication(new MutableClock(REFERENCE), Map.of())) {
            String key = createWorld(context);
            var service = context.getBean(GameClockService.class);
            var executor = Executors.newFixedThreadPool(2);
            var ready = new CountDownLatch(2);
            var go = new CountDownLatch(1);
            try {
                var first = executor.submit(() -> {
                    ready.countDown();
                    assertThat(go.await(10, TimeUnit.SECONDS)).isTrue();
                    return service.initialize(key);
                });
                var second = executor.submit(() -> {
                    ready.countDown();
                    assertThat(go.await(10, TimeUnit.SECONDS)).isTrue();
                    return service.initialize(key);
                });
                assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
                go.countDown();
                assertThat(first.get(15, TimeUnit.SECONDS)).isEqualTo(second.get(15, TimeUnit.SECONDS));
                assertThat(context.getBean(JdbcTemplate.class).queryForObject(
                        "SELECT count(*) FROM world_clock WHERE world_key = ?", Integer.class, key)).isEqualTo(1);
            } finally {
                go.countDown();
                executor.shutdownNow();
            }
        }
    }

    private String createWorld(ConfigurableApplicationContext context) {
        String key = "clock-test-" + UUID.randomUUID();
        var definitions = context.getBean(WorldDefinitionRepository.class);
        var worlds = context.getBean(SharedWorldRepository.class);
        transaction(context).executeWithoutResult(status -> {
            definitions.upsertWorld(new WorldDefinition(key, "Clock test", "World text", "start"));
            definitions.upsertRoom(new RoomDefinition(key, "hall", "Hall", "Room text"));
            definitions.upsertTile(new TileDefinition(key, "start", "hall", 0, 0, 0, "Tile text", true));
            worlds.createIfAbsent(key);
        });
        return key;
    }

    private TransactionTemplate transaction(ConfigurableApplicationContext context) {
        return context.getBean(TransactionTemplate.class);
    }

    private String tupleVersion(ConfigurableApplicationContext context, String key) {
        return context.getBean(JdbcTemplate.class).queryForObject(
                "SELECT xmin::text FROM world_clock WHERE world_key = ?", String.class, key);
    }

    private ConfigurableApplicationContext startApplication(Clock clock, Map<String, String> overrides) {
        var properties = new LinkedHashMap<String, String>();
        properties.put("spring.datasource.url", postgres.getJdbcUrl());
        properties.put("spring.datasource.username", postgres.getUsername());
        properties.put("spring.datasource.password", postgres.getPassword());
        properties.put("spring.main.banner-mode", "off");
        properties.put("logging.level.root", "WARN");
        properties.put("game.clock.real-day-duration", "20m");
        properties.put("game.clock.start-date-time", START.toString());
        properties.put("game.clock.scale-version", "1");
        properties.putAll(overrides);
        String[] arguments = properties.entrySet().stream()
                .map(entry -> "--" + entry.getKey() + "=" + entry.getValue()).toArray(String[]::new);
        return new SpringApplicationBuilder(TextadventureApplication.class)
                .web(WebApplicationType.NONE)
                .initializers(context -> context.getBeanFactory().registerSingleton("clockTestClock", clock))
                .run(arguments);
    }

    private static final class MutableClock extends Clock {
        private volatile Instant now;

        private MutableClock(Instant now) {
            this.now = now;
        }

        void advance(Duration elapsed) {
            now = now.plus(elapsed);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return Clock.fixed(now, zone);
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
