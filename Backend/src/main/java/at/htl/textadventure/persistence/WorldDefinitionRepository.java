package at.htl.textadventure.persistence;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/** Definition-only writes. The future importer must validate the entire content set first. */
@Repository
public class WorldDefinitionRepository {
    private final JdbcTemplate jdbc;

    public WorldDefinitionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void upsertWorld(WorldDefinition world) {
        jdbc.update("""
                INSERT INTO world_definition (world_key, name, description, start_tile_key)
                VALUES (?, ?, ?, ?)
                ON CONFLICT (world_key) DO UPDATE
                SET name = EXCLUDED.name, description = EXCLUDED.description,
                    start_tile_key = EXCLUDED.start_tile_key
                """, world.worldKey(), world.name(), world.description(), world.startTileKey());
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void upsertRoom(RoomDefinition room) {
        jdbc.update("""
                INSERT INTO room_definition (world_key, room_key, name, description)
                VALUES (?, ?, ?, ?)
                ON CONFLICT (world_key, room_key) DO UPDATE
                SET name = EXCLUDED.name, description = EXCLUDED.description
                """, room.worldKey(), room.roomKey(), room.name(), room.description());
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void upsertTile(TileDefinition tile) {
        jdbc.update("""
                INSERT INTO tile_definition (world_key, tile_key, room_key, x, y, z, description, walkable)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (world_key, tile_key) DO UPDATE
                SET room_key = EXCLUDED.room_key, x = EXCLUDED.x, y = EXCLUDED.y, z = EXCLUDED.z,
                    description = EXCLUDED.description, walkable = EXCLUDED.walkable
                """, tile.worldKey(), tile.tileKey(), tile.roomKey(), tile.x(), tile.y(), tile.z(),
                tile.description(), tile.walkable());
    }

    public Optional<WorldDefinition> findWorld(String worldKey) {
        return jdbc.query("SELECT * FROM world_definition WHERE world_key = ?",
                (rs, row) -> new WorldDefinition(rs.getString("world_key"), rs.getString("name"),
                        rs.getString("description"), rs.getString("start_tile_key")), worldKey).stream().findFirst();
    }

    public Optional<RoomDefinition> findRoom(String worldKey, String roomKey) {
        return jdbc.query("SELECT * FROM room_definition WHERE world_key = ? AND room_key = ?",
                (rs, row) -> new RoomDefinition(rs.getString("world_key"), rs.getString("room_key"),
                        rs.getString("name"), rs.getString("description")), worldKey, roomKey).stream().findFirst();
    }

    public Optional<TileDefinition> findTile(String worldKey, String tileKey) {
        return jdbc.query("SELECT * FROM tile_definition WHERE world_key = ? AND tile_key = ?",
                (rs, row) -> new TileDefinition(rs.getString("world_key"), rs.getString("tile_key"),
                        rs.getString("room_key"), rs.getInt("x"), rs.getInt("y"), rs.getInt("z"),
                        rs.getString("description"), rs.getBoolean("walkable")), worldKey, tileKey).stream().findFirst();
    }
}
