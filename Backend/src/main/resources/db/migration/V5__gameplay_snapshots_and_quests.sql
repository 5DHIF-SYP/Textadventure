-- Definition data and mutable runtime snapshots have separate ownership.
-- WorldTransactions serializes all runtime writes, including unique item transfers.
CREATE TABLE gameplay_content (
    world_key TEXT PRIMARY KEY REFERENCES shared_world(world_key) ON DELETE RESTRICT,
    schema_version INTEGER NOT NULL DEFAULT 1 CHECK (schema_version = 1),
    definitions JSONB NOT NULL CHECK (jsonb_typeof(definitions) = 'object')
);
CREATE TABLE world_game_state (
    world_key TEXT PRIMARY KEY REFERENCES gameplay_content(world_key) ON DELETE RESTRICT,
    snapshot JSONB NOT NULL CHECK (jsonb_typeof(snapshot) = 'object')
);
CREATE TABLE player_game_state (
    player_id UUID PRIMARY KEY REFERENCES player_state(player_id) ON DELETE RESTRICT,
    snapshot JSONB NOT NULL CHECK (jsonb_typeof(snapshot) = 'object')
);
CREATE TABLE player_quest_progress (
    player_id UUID NOT NULL REFERENCES player_game_state(player_id) ON DELETE RESTRICT,
    quest_key TEXT NOT NULL CHECK (quest_key ~ '[^[:space:]]'),
    status TEXT NOT NULL CHECK (status IN ('ACTIVE', 'COMPLETED')),
    completed_objectives JSONB NOT NULL CHECK (jsonb_typeof(completed_objectives) = 'array'),
    PRIMARY KEY (player_id, quest_key)
);
-- No progress row means NOT_STARTED. All changes join the world transaction.
