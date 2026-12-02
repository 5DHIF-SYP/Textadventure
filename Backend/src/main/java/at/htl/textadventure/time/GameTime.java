package at.htl.textadventure.time;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;

/** Server-derived snapshot for future authorized views and scheduling, with no real timezone. */
public record GameTime(LocalDate date, LocalTime time, long day, Duration elapsed, long scaleVersion) {
}
