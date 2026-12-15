-- Additive definitions and durable per-player event decisions. V1-V5 remain unchanged.
ALTER TABLE tile_connection_definition ADD COLUMN door_key TEXT
    CHECK (door_key IS NULL OR door_key ~ '[^[:space:]]');

CREATE TABLE player_event_progress (
    player_id UUID NOT NULL REFERENCES player_game_state(player_id) ON DELETE RESTRICT,
    event_key TEXT NOT NULL CHECK (event_key ~ '[^[:space:]]'),
    evaluated_count BIGINT NOT NULL CHECK (evaluated_count > 0),
    fired_count BIGINT NOT NULL CHECK (fired_count >= 0 AND fired_count <= evaluated_count),
    PRIMARY KEY (player_id, event_key)
);

CREATE TABLE world_event_progress (
    world_key TEXT NOT NULL REFERENCES gameplay_content(world_key) ON DELETE RESTRICT,
    event_key TEXT NOT NULL CHECK (event_key ~ '[^[:space:]]'),
    fired BOOLEAN NOT NULL,
    PRIMARY KEY (world_key, event_key)
);
CREATE TABLE player_event_inbox (
    message_id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    player_id UUID NOT NULL REFERENCES player_game_state(player_id) ON DELETE RESTRICT,
    event_key TEXT NOT NULL,
    message TEXT NOT NULL CHECK (message ~ '[^[:space:]]')
);
CREATE INDEX player_event_inbox_player ON player_event_inbox(player_id, message_id);
