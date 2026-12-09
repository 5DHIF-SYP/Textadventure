package at.htl.textadventure.persistence;

import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Repository
public class PlayerStateRepository {
    private static final RowMapper<PlayerState> MAPPER = (rs, row) -> new PlayerState(
            rs.getObject("player_id", UUID.class), rs.getString("world_key"), rs.getString("display_name"),
            rs.getString("current_tile_key"), rs.getLong("version"));

    private final JdbcTemplate jdbc;

    public PlayerStateRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** The UUID must come from trusted server code, never an unauthenticated client. */
    @Transactional(propagation = Propagation.MANDATORY)
    public PlayerState createIfAbsent(UUID playerId, String worldKey, String displayName, String initialTileKey) {
        jdbc.update("""
                INSERT INTO player_state (player_id, world_key, display_name, current_tile_key)
                VALUES (?, ?, ?, ?) ON CONFLICT (player_id) DO NOTHING
                """, playerId, worldKey, displayName, initialTileKey);
        PlayerState player = findById(playerId).orElseThrow();
        if (!player.worldKey().equals(worldKey)) {
            throw new IllegalArgumentException("An existing player cannot be reassigned to another world.");
        }
        return player;
    }

    public Optional<PlayerState> findById(UUID playerId) {
        return jdbc.query("SELECT * FROM player_state WHERE player_id = ?", MAPPER, playerId).stream().findFirst();
    }

    /** Persistence only: the caller must validate the action under the world lock first. */
    @Transactional(propagation = Propagation.MANDATORY)
    public PlayerState savePosition(UUID playerId, String worldKey, String tileKey, long expectedVersion) {
        if (expectedVersion < 0) {
            throw new IllegalArgumentException("Expected player version must be non-negative.");
        }
        return jdbc.query("""
                UPDATE player_state SET current_tile_key = ?, version = version + 1
                WHERE player_id = ? AND world_key = ? AND version = ?
                RETURNING *
                """, MAPPER, tileKey, playerId, worldKey, expectedVersion).stream().findFirst()
                .orElseThrow(() -> new OptimisticLockingFailureException("Player state is missing or has changed."));
    }
}
