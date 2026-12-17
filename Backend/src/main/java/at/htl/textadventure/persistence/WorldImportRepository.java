package at.htl.textadventure.persistence;

import at.htl.textadventure.domain.Direction;
import at.htl.textadventure.worlddefinition.importer.ConnectionDefinition;
import at.htl.textadventure.worlddefinition.importer.GameTimeDefinition;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/** SQL for definition synchronization. Every method joins the import transaction. */
@Repository
@Transactional(propagation = Propagation.MANDATORY)
public class WorldImportRepository {
    private static final String APPLICATION_TABLES = """
            player_session, player_identity, player_state, player_game_state,
            player_quest_progress, player_event_progress, player_event_inbox, world_event_progress,
            world_clock, world_story_clock, story_compatibility_archive, world_game_state,
            gameplay_content, shared_world, tile_connection_definition, world_time_definition,
            tile_definition, room_definition, world_definition
            """;
    private final JdbcTemplate jdbc;

    public WorldImportRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Serialize first import as well as repeated imports, even before a world row exists. */
    public void lockImport() {
        // Fixed application namespace; all instances acquire this before the world row lock.
        jdbc.execute("SELECT pg_advisory_xact_lock(8462030501)");
    }

    public Set<String> worldKeys() {
        return Set.copyOf(jdbc.queryForList("SELECT world_key FROM world_definition", String.class));
    }

    /** Clear application data in the import transaction. The schema and Flyway history are retained. */
    public void clearApplicationData() {
        // Fail promptly if gameplay is using the tables. The surrounding transaction releases acquired locks.
        try {
            jdbc.execute("LOCK TABLE " + APPLICATION_TABLES + " IN ACCESS EXCLUSIVE MODE NOWAIT");
        } catch (UncategorizedSQLException failure) {
            if ("55P03".equals(failure.getSQLException().getSQLState())) {
                throw new CannotAcquireLockException("Game tables are in use.", failure);
            }
            throw failure;
        }
        jdbc.execute("TRUNCATE " + APPLICATION_TABLES + " RESTART IDENTITY");
    }

    public Set<String> roomKeys(String worldKey) {
        return Set.copyOf(jdbc.queryForList("SELECT room_key FROM room_definition WHERE world_key = ?", String.class, worldKey));
    }

    public Set<String> tileKeys(String worldKey) {
        return Set.copyOf(jdbc.queryForList("SELECT tile_key FROM tile_definition WHERE world_key = ?", String.class, worldKey));
    }

    public List<TileDefinition> tiles(String worldKey) {
        return jdbc.query("SELECT * FROM tile_definition WHERE world_key = ? ORDER BY tile_key",
                (rs, row) -> new TileDefinition(worldKey, rs.getString("tile_key"), rs.getString("room_key"), rs.getInt("x"),
                        rs.getInt("y"), rs.getInt("z"), rs.getString("description"), rs.getBoolean("walkable")), worldKey);
    }

    /** Remove an exit that the authored map no longer contains. Exits carry no runtime state. */
    public void deleteConnection(String worldKey, String fromTileKey, Direction direction) {
        jdbc.update("DELETE FROM tile_connection_definition WHERE world_key = ? AND from_tile_key = ? AND direction = ?",
                worldKey, fromTileKey, direction.name());
    }

    /** Delete a tile after every runtime reference and exit has been moved away from it. */
    public void deleteTile(String worldKey, String tileKey) {
        jdbc.update("DELETE FROM tile_definition WHERE world_key = ? AND tile_key = ?", worldKey, tileKey);
    }

    public List<ConnectionDefinition> connections(String worldKey) {
        return jdbc.query("""
                SELECT from_tile_key, direction, to_tile_key, door_key FROM tile_connection_definition
                WHERE world_key = ? ORDER BY from_tile_key, direction
                """, (rs, row) -> new ConnectionDefinition(rs.getString("from_tile_key"),
                Direction.valueOf(rs.getString("direction")), rs.getString("to_tile_key"),
                Optional.ofNullable(rs.getString("door_key"))), worldKey);
    }

    public void upsertConnection(String worldKey, ConnectionDefinition edge) {
        jdbc.update("""
                INSERT INTO tile_connection_definition (world_key, from_tile_key, direction, to_tile_key, door_key)
                VALUES (?, ?, ?, ?, ?) ON CONFLICT (world_key, from_tile_key, direction)
                DO UPDATE SET to_tile_key = EXCLUDED.to_tile_key, door_key = EXCLUDED.door_key
                """, worldKey, edge.fromTileKey(), edge.direction().name(), edge.toTileKey(), edge.doorKey().orElse(null));
    }

    public Optional<GameTimeDefinition> gameTime(String worldKey) {
        return jdbc.query("SELECT * FROM world_time_definition WHERE world_key = ?",
                (rs, row) -> new GameTimeDefinition(rs.getObject("start_date_time", java.time.LocalDateTime.class),
                        rs.getBigDecimal("real_seconds_per_game_day"), rs.getLong("scale_version")), worldKey).stream().findFirst();
    }

    public void upsertGameTime(String worldKey, GameTimeDefinition time) {
        jdbc.update("""
                INSERT INTO world_time_definition (world_key, start_date_time, real_seconds_per_game_day, scale_version)
                VALUES (?, ?, ?, ?) ON CONFLICT (world_key) DO UPDATE
                SET start_date_time = EXCLUDED.start_date_time,
                    real_seconds_per_game_day = EXCLUDED.real_seconds_per_game_day,
                    scale_version = EXCLUDED.scale_version
                """, worldKey, time.startDateTime(), time.realSecondsPerGameDay(), time.scaleVersion());
    }
}
