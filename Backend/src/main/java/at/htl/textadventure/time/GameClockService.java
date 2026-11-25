package at.htl.textadventure.time;

import at.htl.textadventure.application.WorldTransactions;
import at.htl.textadventure.config.GameClockProperties;
import org.springframework.stereotype.Service;

import java.math.BigInteger;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/** Continuously derives time from PostgreSQL references; no ticker or mutable process clock. */
@Service
public class GameClockService {
    private static final BigInteger NANOS_PER_SECOND = BigInteger.valueOf(1_000_000_000L);
    private static final BigInteger NANOS_PER_GAME_DAY = NANOS_PER_SECOND.multiply(BigInteger.valueOf(86_400));
    private final GameClockStore store;
    private final WorldTransactions transactions;
    private final Clock clock;
    private final GameClockProperties properties;

    public GameClockService(GameClockStore store, WorldTransactions transactions, Clock clock,
                            GameClockProperties properties) {
        this.store = store;
        this.transactions = transactions;
        this.clock = clock;
        this.properties = properties;
    }

    /** Read-only. The caller must obtain the world key from trusted server state. */
    public GameTime current(String worldKey) {
        validateKey(worldKey);
        var anchor = store.find(worldKey)
                .orElseThrow(() -> new IllegalStateException("Game clock is not initialized for this world."));
        return snapshot(anchor, now());
    }

    /**
     * Initializes an existing shared world once, or applies a deliberate higher-version scale.
     * Importers call this after creating validated world data; startup calls it for existing worlds.
     * A failed transition rolls back; it never replaces player/world progress or the calendar origin.
     */
    public GameTime initialize(String worldKey) {
        validateKey(worldKey);
        return transactions.inWorld(worldKey, world -> {
            Instant instant = now();
            var previous = store.find(worldKey);
            if (previous.isEmpty()) {
                var anchor = new GameClockAnchor(worldKey, instant, Duration.ZERO, properties.startDateTime(),
                        properties.realDayDuration(), properties.scaleVersion());
                store.insert(anchor);
                return snapshot(anchor, instant);
            }
            var anchor = previous.orElseThrow();
            if (!anchor.startDateTime().equals(properties.startDateTime())) {
                throw new IllegalStateException("Game clock calendar origin differs from persisted state; restore configuration. Time was not reset.");
            }
            if (properties.scaleVersion() < anchor.scaleVersion()) {
                throw new IllegalStateException("Game clock scale version cannot decrease; restore the persisted version or configure a higher one.");
            }
            if (properties.scaleVersion() == anchor.scaleVersion()) {
                if (!properties.realDayDuration().equals(anchor.realDayDuration())) {
                    throw new IllegalStateException("Game clock scale changed without increasing game.clock.scale-version. Time was not reset.");
                }
                return snapshot(anchor, instant);
            }
            // First count all inactivity/downtime at the old persisted scale, then change the rate.
            var updated = new GameClockAnchor(worldKey, instant, elapsed(anchor, instant), anchor.startDateTime(),
                    properties.realDayDuration(), properties.scaleVersion());
            store.replace(updated, anchor.scaleVersion());
            return snapshot(updated, instant);
        });
    }

    private Instant now() {
        // Match PostgreSQL timestamptz precision on both reads and transitions.
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }

    private GameTime snapshot(GameClockAnchor anchor, Instant instant) {
        Duration elapsed = elapsed(anchor, instant);
        var dateTime = anchor.startDateTime().plusSeconds(elapsed.getSeconds()).plusNanos(elapsed.getNano());
        long day = ChronoUnit.DAYS.between(anchor.startDateTime().toLocalDate(), dateTime.toLocalDate()) + 1;
        return new GameTime(dateTime.toLocalDate(), dateTime.toLocalTime(), day, elapsed, anchor.scaleVersion());
    }

    private Duration elapsed(GameClockAnchor anchor, Instant instant) {
        if (instant.isBefore(anchor.referenceInstant())) {
            throw new IllegalStateException("Real UTC time precedes the persisted game clock reference; check the system clock. State was not reset.");
        }
        BigInteger realNanos = nanos(Duration.between(anchor.referenceInstant(), instant));
        BigInteger gameNanos = realNanos.multiply(NANOS_PER_GAME_DAY).divide(nanos(anchor.realDayDuration()))
                .add(nanos(anchor.baseElapsed()));
        BigInteger[] parts = gameNanos.divideAndRemainder(NANOS_PER_SECOND);
        return Duration.ofSeconds(parts[0].longValueExact(), parts[1].longValueExact());
    }

    private BigInteger nanos(Duration duration) {
        return BigInteger.valueOf(duration.getSeconds()).multiply(NANOS_PER_SECOND)
                .add(BigInteger.valueOf(duration.getNano()));
    }

    private void validateKey(String worldKey) {
        if (worldKey == null || worldKey.isBlank()) {
            throw new IllegalArgumentException("World key must not be blank.");
        }
    }
}
