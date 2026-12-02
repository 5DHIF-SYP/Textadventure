-- E12-05: definition-owned data only; no runtime state is reset or seeded.
CREATE TABLE tile_connection_definition (
    world_key TEXT NOT NULL,
    from_tile_key TEXT NOT NULL,
    direction TEXT NOT NULL CHECK (direction IN ('NORTH', 'EAST', 'SOUTH', 'WEST')),
    to_tile_key TEXT NOT NULL,
    PRIMARY KEY (world_key, from_tile_key, direction),
    CHECK (from_tile_key <> to_tile_key),
    FOREIGN KEY (world_key, from_tile_key)
        REFERENCES tile_definition(world_key, tile_key) ON DELETE RESTRICT,
    FOREIGN KEY (world_key, to_tile_key)
        REFERENCES tile_definition(world_key, tile_key) ON DELETE RESTRICT
);
CREATE INDEX connection_target_idx ON tile_connection_definition(world_key, to_tile_key);

-- Authored clock hints, NOT a runtime clock reference or effective time scale.
CREATE TABLE world_time_definition (
    world_key TEXT PRIMARY KEY REFERENCES world_definition(world_key) ON DELETE RESTRICT,
    start_date_time TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    real_seconds_per_game_day NUMERIC NOT NULL CHECK (
        real_seconds_per_game_day > 0 AND real_seconds_per_game_day < 'Infinity'::numeric
    ),
    scale_version BIGINT NOT NULL CHECK (scale_version > 0)
);

-- Permit valid coordinate swaps in one atomic import. Existing uniqueness is
-- retained and checked at commit; stable tile keys and runtime FKs do not change.
ALTER TABLE tile_definition DROP CONSTRAINT tile_definition_world_key_x_y_z_key;
ALTER TABLE tile_definition ADD CONSTRAINT tile_coordinates_unique
    UNIQUE (world_key, x, y, z) DEFERRABLE INITIALLY DEFERRED;
