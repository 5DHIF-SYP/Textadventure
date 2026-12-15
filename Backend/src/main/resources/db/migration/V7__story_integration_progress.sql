-- Additive chapter integration; never rewrite published V1-V6 or reset player progress.
CREATE TABLE world_story_clock (
    world_key TEXT PRIMARY KEY REFERENCES gameplay_content(world_key) ON DELETE RESTRICT,
    last_coin_period BIGINT NOT NULL CHECK (last_coin_period >= 0)
);
-- Preserve the previous demo's definitions/keys while the authored campus replaces its layout.
CREATE TABLE story_compatibility_archive (
    world_key TEXT PRIMARY KEY REFERENCES gameplay_content(world_key) ON DELETE RESTRICT,
    map_snapshot JSONB NOT NULL CHECK (jsonb_typeof(map_snapshot) = 'object'),
    definitions JSONB NOT NULL CHECK (jsonb_typeof(definitions) = 'object')
);
