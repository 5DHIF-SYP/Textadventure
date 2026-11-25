-- E11/E12 foundation only: definitions are separate from runtime state.
-- No authored content, demo players, sessions, or gameplay rules are seeded here.
CREATE TABLE world_definition (
    world_key TEXT PRIMARY KEY CHECK (world_key ~ '[^[:space:]]'),
    name TEXT NOT NULL CHECK (name ~ '[^[:space:]]'),
    description TEXT NOT NULL,
    start_tile_key TEXT NOT NULL CHECK (start_tile_key ~ '[^[:space:]]')
);

CREATE TABLE room_definition (
    world_key TEXT NOT NULL REFERENCES world_definition(world_key) ON DELETE RESTRICT,
    room_key TEXT NOT NULL CHECK (room_key ~ '[^[:space:]]'),
    name TEXT NOT NULL CHECK (name ~ '[^[:space:]]'),
    description TEXT NOT NULL,
    PRIMARY KEY (world_key, room_key)
);

CREATE TABLE tile_definition (
    world_key TEXT NOT NULL,
    tile_key TEXT NOT NULL CHECK (tile_key ~ '[^[:space:]]'),
    room_key TEXT NOT NULL,
    x INTEGER NOT NULL,
    y INTEGER NOT NULL,
    z INTEGER NOT NULL,
    description TEXT NOT NULL,
    walkable BOOLEAN NOT NULL,
    PRIMARY KEY (world_key, tile_key),
    UNIQUE (world_key, x, y, z),
    FOREIGN KEY (world_key, room_key)
        REFERENCES room_definition(world_key, room_key) ON DELETE RESTRICT
);

-- World and its spawn tile must be inserted in one transaction. The circular
-- reference is checked at commit so neither an incomplete world nor an orphan
-- spawn can be committed. Walkability remains an importer/engine validation.
ALTER TABLE world_definition ADD CONSTRAINT world_start_tile_fk
    FOREIGN KEY (world_key, start_tile_key)
    REFERENCES tile_definition(world_key, tile_key)
    ON DELETE NO ACTION DEFERRABLE INITIALLY DEFERRED;

CREATE TABLE shared_world (
    world_key TEXT PRIMARY KEY REFERENCES world_definition(world_key) ON DELETE RESTRICT
);

CREATE TABLE player_state (
    player_id UUID PRIMARY KEY,
    world_key TEXT NOT NULL REFERENCES shared_world(world_key) ON DELETE RESTRICT,
    display_name TEXT NOT NULL CHECK (display_name ~ '[^[:space:]]'),
    current_tile_key TEXT NOT NULL,
    version BIGINT NOT NULL DEFAULT 0 CHECK (version >= 0),
    FOREIGN KEY (world_key, current_tile_key)
        REFERENCES tile_definition(world_key, tile_key) ON DELETE RESTRICT
);

CREATE INDEX tile_room_idx ON tile_definition(world_key, room_key);
CREATE INDEX player_tile_idx ON player_state(world_key, current_tile_key);
