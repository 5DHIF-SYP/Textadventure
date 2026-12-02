package at.htl.textadventure.persistence;

import at.htl.textadventure.time.GameClockAnchor;
import at.htl.textadventure.time.GameClockStore;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

/** Clock persistence only; elapsed-time calculation and scale policy belong to the time service. */
@Repository
public class JdbcGameClockStore implements GameClockStore {
    private static final RowMapper<GameClockAnchor> MAPPER = (result, row) -> new GameClockAnchor(
            result.getString("world_key"),
            result.getObject("reference_instant", OffsetDateTime.class).toInstant(),
            Duration.ofSeconds(result.getLong("base_elapsed_seconds"), result.getInt("base_elapsed_nanos")),
            result.getObject("start_date_time", LocalDateTime.class),
            Duration.ofNanos(result.getLong("real_day_nanos")),
            result.getLong("scale_version"));

    private final JdbcTemplate jdbc;

    public JdbcGameClockStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<String> findWorldKeys() {
        return jdbc.queryForList("SELECT world_key FROM shared_world ORDER BY world_key", String.class);
    }

    @Override
    public Optional<GameClockAnchor> find(String worldKey) {
        return jdbc.query("SELECT * FROM world_clock WHERE world_key = ?", MAPPER, worldKey).stream().findFirst();
    }

    /** The caller acquires the shared-world lock before initializing its clock. */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void insert(GameClockAnchor anchor) {
        jdbc.update("""
                INSERT INTO world_clock (world_key, reference_instant, base_elapsed_seconds,
                                         base_elapsed_nanos, start_date_time, real_day_nanos, scale_version)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, anchor.worldKey(), OffsetDateTime.ofInstant(anchor.referenceInstant(), ZoneOffset.UTC),
                anchor.baseElapsed().getSeconds(), anchor.baseElapsed().getNano(), anchor.startDateTime(),
                anchor.realDayDuration().toNanos(), anchor.scaleVersion());
    }

    /** A scale transition must preserve the epoch and advance the expected existing version. */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void replace(GameClockAnchor anchor, long expectedScaleVersion) {
        if (expectedScaleVersion <= 0 || anchor.scaleVersion() <= expectedScaleVersion) {
            throw new IllegalArgumentException("The replacement scale version must exceed the expected version.");
        }
        int changed = jdbc.update("""
                UPDATE world_clock
                SET reference_instant = ?, base_elapsed_seconds = ?, base_elapsed_nanos = ?,
                    real_day_nanos = ?, scale_version = ?
                WHERE world_key = ? AND scale_version = ? AND start_date_time = ?
                """, OffsetDateTime.ofInstant(anchor.referenceInstant(), ZoneOffset.UTC),
                anchor.baseElapsed().getSeconds(), anchor.baseElapsed().getNano(),
                anchor.realDayDuration().toNanos(), anchor.scaleVersion(), anchor.worldKey(),
                expectedScaleVersion, anchor.startDateTime());
        if (changed != 1) {
            throw new OptimisticLockingFailureException("The clock is missing or its epoch/version has changed.");
        }
    }
}
