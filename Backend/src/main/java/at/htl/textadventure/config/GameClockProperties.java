package at.htl.textadventure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.Duration;
import java.time.LocalDateTime;

@ConfigurationProperties("game.clock")
public record GameClockProperties(@DefaultValue("PT20M") Duration realDayDuration,
                                  @DefaultValue("2000-09-01T08:00:00")
                                  @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startDateTime,
                                  @DefaultValue("1") long scaleVersion) {
    public GameClockProperties {
        if (realDayDuration == null || realDayDuration.compareTo(Duration.ofSeconds(1)) < 0
                || realDayDuration.compareTo(Duration.ofDays(365)) > 0) {
            throw new IllegalArgumentException("game.clock.real-day-duration must be between one second and 365 days.");
        }
        if (startDateTime == null || startDateTime.getNano() % 1000 != 0) {
            throw new IllegalArgumentException("game.clock.start-date-time requires an ISO local date/time with microsecond precision.");
        }
        if (scaleVersion < 1) {
            throw new IllegalArgumentException("game.clock.scale-version must be positive.");
        }
    }
}
