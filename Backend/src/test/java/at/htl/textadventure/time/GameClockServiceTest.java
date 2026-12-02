package at.htl.textadventure.time;

import at.htl.textadventure.application.WorldTransactions;
import at.htl.textadventure.config.GameClockProperties;
import at.htl.textadventure.persistence.SharedWorld;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class GameClockServiceTest {
    private static final String WORLD = "main-world";
    private static final Instant REFERENCE = Instant.parse("2026-11-25T12:00:00Z");
    private static final LocalDateTime EPOCH = LocalDateTime.parse("2000-09-01T08:00:00");
    private static final Duration REAL_DAY = Duration.ofMinutes(20);

    private final MemoryStore store = new MemoryStore();
    private final WorldTransactions transactions = mock(WorldTransactions.class);
    private final Clock clock = mock(Clock.class);
    private GameClockService service;

    @BeforeEach
    void setUp() {
        when(clock.instant()).thenReturn(REFERENCE);
        doAnswer(call -> {
            Function<SharedWorld, ?> work = call.getArgument(1);
            return work.apply(new SharedWorld(call.getArgument(0)));
        }).when(transactions).inWorld(anyString(), any());
        service = configured(REAL_DAY, EPOCH, 1);
    }

    private GameClockService configured(Duration realDay, LocalDateTime epoch, long version) {
        return new GameClockService(store, transactions, clock, new GameClockProperties(realDay, epoch, version));
    }

    private GameClockAnchor persist(Duration baseElapsed, Duration realDay, long version) {
        var anchor = new GameClockAnchor(WORLD, REFERENCE, baseElapsed, EPOCH, realDay, version);
        store.rows.put(WORLD, anchor);
        return anchor;
    }

    private GameTime at(Instant instant) {
        when(clock.instant()).thenReturn(instant);
        return service.current(WORLD);
    }

    @Test
    @DisplayName("E08-01/E08-03: explicit initialization starts day one under the existing world lock")
    void initializesOnlyTheRequestedExistingWorld() {
        assertThat(service.initialize(WORLD)).isEqualTo(new GameTime(
                LocalDate.of(2000, 9, 1), LocalTime.of(8, 0), 1, Duration.ZERO, 1));
        assertThat(store.rows).containsOnlyKeys(WORLD);
        assertThat(store.rows.get(WORLD)).isEqualTo(new GameClockAnchor(
                WORLD, REFERENCE, Duration.ZERO, EPOCH, REAL_DAY, 1));
        assertThat(store.inserts).isEqualTo(1);
        assertThat(store.replacements).isZero();
        verify(transactions).inWorld(eq(WORLD), any());
    }

    @Test
    @DisplayName("E08-02/E08-03: a ten-second real interval advances twelve game minutes without writes")
    void currentAddsScaledTimeToThePersistedBaseAndOnlyReads() {
        var anchor = persist(Duration.ofSeconds(10), REAL_DAY, 1);
        when(clock.instant()).thenReturn(REFERENCE.plusSeconds(10));

        var expected = new GameTime(LocalDate.of(2000, 9, 1), LocalTime.of(8, 12, 10),
                1, Duration.ofSeconds(730), 1);
        assertThat(service.current(WORLD)).isEqualTo(expected);
        assertThat(service.current(WORLD)).isEqualTo(expected);
        assertThat(store.rows.get(WORLD)).isSameAs(anchor);
        assertThat(store.inserts + store.replacements).isZero();
        verifyNoInteractions(transactions);
    }

    @Test
    @DisplayName("E08-01/E08-02: twenty real minutes advance one complete game date")
    void twentyRealMinutesAreOneGameDay() {
        persist(Duration.ZERO, REAL_DAY, 1);
        assertThat(at(REFERENCE.plus(REAL_DAY))).isEqualTo(new GameTime(
                LocalDate.of(2000, 9, 2), LocalTime.of(8, 0), 2, Duration.ofDays(1), 1));
        assertThat(at(REFERENCE.plus(REAL_DAY.multipliedBy(3)))).isEqualTo(new GameTime(
                LocalDate.of(2000, 9, 4), LocalTime.of(8, 0), 4, Duration.ofDays(3), 1));
    }

    @Test
    @DisplayName("E08-01: game day increments at calendar midnight rather than after twenty-four elapsed hours")
    void calendarMidnightChangesDateAndDay() {
        persist(Duration.ZERO, REAL_DAY, 1);
        assertThat(at(REFERENCE.plusSeconds(799))).isEqualTo(new GameTime(
                LocalDate.of(2000, 9, 1), LocalTime.of(23, 58, 48), 1, Duration.ofSeconds(57_528), 1));
        assertThat(at(REFERENCE.plusSeconds(800))).isEqualTo(new GameTime(
                LocalDate.of(2000, 9, 2), LocalTime.MIDNIGHT, 2, Duration.ofHours(16), 1));
    }

    @Test
    @DisplayName("E08-01: an authored late-night origin rolls over independently of real UTC midnight")
    void respectsTheConfiguredCalendarOrigin() {
        var lateOrigin = LocalDateTime.parse("2000-12-31T23:59:30");
        store.rows.put(WORLD, new GameClockAnchor(WORLD, REFERENCE, Duration.ZERO, lateOrigin, REAL_DAY, 1));
        assertThat(at(REFERENCE.plusSeconds(1))).isEqualTo(new GameTime(
                LocalDate.of(2001, 1, 1), LocalTime.of(0, 0, 42), 2, Duration.ofSeconds(72), 1));
    }

    @Test
    @DisplayName("E08-02: fractional scale uses exact integer arithmetic with nanosecond game-time results")
    void fractionalScaleRoundsOnlyTheSnapshot() {
        var fractionalDay = Duration.ofSeconds(1, 1);
        persist(Duration.ZERO, fractionalDay, 7);
        assertThat(at(REFERENCE.plusNanos(1_000))).isEqualTo(new GameTime(
                EPOCH.toLocalDate(), LocalTime.of(8, 0, 0, 86_399_999), 1, Duration.ofNanos(86_399_999), 7));
        // One real second is one nanosecond short of this configured complete day.
        assertThat(at(REFERENCE.plusSeconds(1)).elapsed()).isEqualTo(Duration.ofDays(1).minusNanos(86_400));
        assertThat(store.inserts + store.replacements).isZero();
    }

    @Test
    @DisplayName("E08-05/E08-09: clock snapshots and stored references share PostgreSQL microsecond precision")
    void submicrosecondWallTimeIsTruncatedConsistently() {
        when(clock.instant()).thenReturn(REFERENCE.plusNanos(123_456_789));
        assertThat(service.initialize(WORLD).elapsed()).isZero();
        var anchor = store.rows.get(WORLD);
        assertThat(anchor.referenceInstant()).isEqualTo(REFERENCE.plusNanos(123_456_000));
        assertThat(at(REFERENCE.plusNanos(123_456_999)).elapsed()).isZero();
        assertThat(at(REFERENCE.plusNanos(123_457_001)).elapsed()).isEqualTo(Duration.ofNanos(72_000));
    }

    @Test
    @DisplayName("E08-05: long inactivity beyond 292 game years does not overflow a nanosecond long")
    void supportsLongElapsedTimeWithoutNanosecondOverflow() {
        persist(Duration.ZERO, REAL_DAY, 1);
        var elapsed = Duration.ofDays(144_000);
        var snapshot = at(REFERENCE.plus(Duration.ofDays(2_000)));
        assertThat(snapshot.elapsed()).isEqualTo(elapsed);
        assertThat(snapshot.date()).isEqualTo(EPOCH.toLocalDate().plusDays(144_000));
        assertThat(snapshot.time()).isEqualTo(LocalTime.of(8, 0));
        assertThat(snapshot.day()).isEqualTo(144_001);
    }

    @Test
    @DisplayName("E08-03/E08-05: inactivity and a reconstructed service use persisted scale until explicitly changed")
    void restartAndNewConfigurationDoNotChangeCurrentTime() {
        var anchor = persist(Duration.ofHours(2), REAL_DAY, 1);
        when(clock.instant()).thenReturn(REFERENCE.plusSeconds(600));
        var beforeRestart = service.current(WORLD);
        service = configured(Duration.ofMinutes(40), EPOCH, 2);
        assertThat(service.current(WORLD)).isEqualTo(beforeRestart);
        assertThat(beforeRestart.elapsed()).isEqualTo(Duration.ofHours(14));
        assertThat(beforeRestart.scaleVersion()).isEqualTo(1);
        assertThat(store.rows.get(WORLD)).isSameAs(anchor);
        assertThat(store.inserts + store.replacements).isZero();
    }

    @Test
    @DisplayName("E08-05: repeated initialization never resets an existing clock or its elapsed base")
    void repeatedInitializationPreservesTheReference() {
        var anchor = persist(Duration.ofMinutes(3), REAL_DAY, 1);
        when(clock.instant()).thenReturn(REFERENCE.plusSeconds(10));
        assertThat(service.initialize(WORLD).elapsed()).isEqualTo(Duration.ofMinutes(15));
        assertThat(service.initialize(WORLD).elapsed()).isEqualTo(Duration.ofMinutes(15));
        assertThat(store.rows.get(WORLD)).isSameAs(anchor);
        assertThat(store.inserts + store.replacements).isZero();
    }

    @Test
    @DisplayName("E08-02/E08-05: higher-version scale transition counts downtime at the old rate and preserves continuity")
    void versionedScaleChangeReanchorsWithoutChangingTheCurrentTime() {
        persist(Duration.ZERO, REAL_DAY, 1);
        when(clock.instant()).thenReturn(REFERENCE.plusSeconds(600));
        var oldSnapshot = service.current(WORLD);
        service = configured(Duration.ofMinutes(40), EPOCH, 2);

        var transitioned = service.initialize(WORLD);
        assertThat(transitioned).isEqualTo(new GameTime(oldSnapshot.date(), oldSnapshot.time(), oldSnapshot.day(),
                oldSnapshot.elapsed(), 2));
        assertThat(store.rows.get(WORLD)).isEqualTo(new GameClockAnchor(WORLD, REFERENCE.plusSeconds(600),
                Duration.ofHours(12), EPOCH, Duration.ofMinutes(40), 2));
        assertThat(store.replacements).isEqualTo(1);
        assertThat(store.lastExpectedVersion).isEqualTo(1);
        assertThat(at(REFERENCE.plusSeconds(660))).isEqualTo(new GameTime(
                LocalDate.of(2000, 9, 1), LocalTime.of(20, 36), 1, Duration.ofMinutes(756), 2));
    }

    @ParameterizedTest
    @MethodSource("incompatibleConfigurations")
    @DisplayName("E08-05/NFR-05: incompatible scale or epoch configuration cannot overwrite an existing clock")
    void rejectsIncompatibleConfigurationWithoutWrites(GameClockProperties properties) {
        var anchor = persist(Duration.ofHours(2), REAL_DAY, 2);
        service = new GameClockService(store, transactions, clock, properties);
        assertThatThrownBy(() -> service.initialize(WORLD)).isInstanceOf(IllegalStateException.class);
        assertThat(store.rows.get(WORLD)).isSameAs(anchor);
        assertThat(store.inserts + store.replacements).isZero();
    }

    static Stream<GameClockProperties> incompatibleConfigurations() {
        return Stream.of(
                new GameClockProperties(Duration.ofMinutes(40), EPOCH, 2),
                new GameClockProperties(REAL_DAY, EPOCH, 1),
                new GameClockProperties(REAL_DAY, EPOCH.plusDays(1), 2),
                new GameClockProperties(Duration.ofMinutes(40), EPOCH.plusDays(1), 3));
    }

    @Test
    @DisplayName("E08-05: wall time before the persisted reference fails without reset or reanchoring")
    void rejectsClockRollbackBeforeTheReference() {
        var anchor = persist(Duration.ofDays(1), REAL_DAY, 1);
        when(clock.instant()).thenReturn(REFERENCE.minusNanos(1_000));
        assertThatThrownBy(() -> service.current(WORLD)).isInstanceOf(IllegalStateException.class);
        service = configured(Duration.ofMinutes(40), EPOCH, 2);
        assertThatThrownBy(() -> service.initialize(WORLD)).isInstanceOf(IllegalStateException.class);
        assertThat(store.rows.get(WORLD)).isSameAs(anchor);
        assertThat(store.inserts + store.replacements).isZero();
    }

    @Test
    @DisplayName("E08-03/E08-09: reads remain stateless when the wall clock moves backwards within the anchor interval")
    void usesTheInjectedWallClockWithoutProcessLocalMonotonicState() {
        persist(Duration.ZERO, REAL_DAY, 1);
        assertThat(at(REFERENCE.plusSeconds(10)).elapsed()).isEqualTo(Duration.ofSeconds(720));
        assertThat(at(REFERENCE.plusSeconds(9)).elapsed()).isEqualTo(Duration.ofSeconds(648));
        assertThat(store.inserts + store.replacements).isZero();
    }

    @Test
    @DisplayName("E08-03: a read of an uninitialized world cannot create clock or world state")
    void currentRejectsMissingAnchorWithoutInitialization() {
        assertThatThrownBy(() -> service.current(WORLD)).isInstanceOf(IllegalStateException.class);
        assertThat(store.rows).isEmpty();
        assertThat(store.inserts + store.replacements).isZero();
        verifyNoInteractions(transactions);
    }

    @Test
    @DisplayName("E08-03: initialization of a missing shared world fails through the existing transaction boundary")
    void initializeDoesNotCreateAMissingSharedWorld() {
        doThrow(new NoSuchElementException("Shared world does not exist."))
                .when(transactions).inWorld(eq(WORLD), any());
        assertThatThrownBy(() -> service.initialize(WORLD)).isInstanceOf(NoSuchElementException.class);
        assertThat(store.rows).isEmpty();
        assertThat(store.inserts + store.replacements).isZero();
    }

    @ParameterizedTest
    @MethodSource("invalidWorldKeys")
    @DisplayName("NFR-05/NFR-06: malformed world keys cannot read or initialize clocks")
    void rejectsMalformedWorldKeys(String worldKey) {
        assertThatThrownBy(() -> service.current(worldKey)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.initialize(worldKey)).isInstanceOf(IllegalArgumentException.class);
        assertThat(store.finds).isZero();
        assertThat(store.inserts + store.replacements).isZero();
        verifyNoInteractions(transactions);
    }

    static Stream<String> invalidWorldKeys() {
        return Stream.of(null, "", " ", "\t\n", "\u2003");
    }

    private static final class MemoryStore implements GameClockStore {
        private final Map<String, GameClockAnchor> rows = new HashMap<>();
        private int finds;
        private int inserts;
        private int replacements;
        private long lastExpectedVersion;

        @Override
        public List<String> findWorldKeys() {
            return List.copyOf(rows.keySet());
        }

        @Override
        public Optional<GameClockAnchor> find(String worldKey) {
            finds++;
            return Optional.ofNullable(rows.get(worldKey));
        }

        @Override
        public void insert(GameClockAnchor anchor) {
            inserts++;
            rows.put(anchor.worldKey(), anchor);
        }

        @Override
        public void replace(GameClockAnchor anchor, long expectedScaleVersion) {
            replacements++;
            lastExpectedVersion = expectedScaleVersion;
            rows.put(anchor.worldKey(), anchor);
        }
    }
}
