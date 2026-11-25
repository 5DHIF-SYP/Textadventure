package at.htl.textadventure.time;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Objects;

/** Persisted reference for one world; elapsed seconds and nanos are stored separately. */
public record GameClockAnchor(String worldKey, Instant referenceInstant, Duration baseElapsed,
                              LocalDateTime startDateTime, Duration realDayDuration, long scaleVersion) {
    public GameClockAnchor {
        if (worldKey == null || worldKey.isBlank()) {
            throw new IllegalArgumentException("World key must not be blank.");
        }
        Objects.requireNonNull(referenceInstant, "referenceInstant");
        Objects.requireNonNull(baseElapsed, "baseElapsed");
        Objects.requireNonNull(startDateTime, "startDateTime");
        Objects.requireNonNull(realDayDuration, "realDayDuration");
        if (baseElapsed.isNegative() || scaleVersion < 1) {
            throw new IllegalArgumentException("Elapsed time must be non-negative and scale version positive.");
        }
        if (realDayDuration.compareTo(Duration.ofSeconds(1)) < 0
                || realDayDuration.compareTo(Duration.ofDays(365)) > 0) {
            throw new IllegalArgumentException("Real game-day duration must be between one second and 365 days.");
        }
        if (referenceInstant.getNano() % 1000 != 0 || startDateTime.getNano() % 1000 != 0) {
            throw new IllegalArgumentException("Clock reference and calendar origin require microsecond precision.");
        }
    }
}
