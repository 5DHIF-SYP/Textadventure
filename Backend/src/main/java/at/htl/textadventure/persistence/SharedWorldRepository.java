package at.htl.textadventure.persistence;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@Repository
public class SharedWorldRepository {
    private final JdbcTemplate jdbc;

    public SharedWorldRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Explicit initialization only; calling again never overwrites runtime state. */
    @Transactional(propagation = Propagation.MANDATORY)
    public SharedWorld createIfAbsent(String worldKey) {
        jdbc.update("INSERT INTO shared_world (world_key) VALUES (?) ON CONFLICT (world_key) DO NOTHING", worldKey);
        return findByKey(worldKey).orElseThrow();
    }

    public Optional<SharedWorld> findByKey(String worldKey) {
        return jdbc.query("SELECT world_key FROM shared_world WHERE world_key = ?",
                (rs, row) -> new SharedWorld(rs.getString("world_key")), worldKey).stream().findFirst();
    }

    /** All rule-sensitive reads and writes must happen AFTER acquiring this lock. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<SharedWorld> lockByKey(String worldKey) {
        return jdbc.query("SELECT world_key FROM shared_world WHERE world_key = ? FOR UPDATE",
                (rs, row) -> new SharedWorld(rs.getString("world_key")), worldKey).stream().findFirst();
    }
}
