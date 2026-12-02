-- E08-01/E08-05: one durable mathematical clock anchor per existing shared world.
-- No world is created, seeded or reset by this additive migration.
CREATE TABLE world_clock (
    world_key TEXT PRIMARY KEY REFERENCES shared_world(world_key) ON DELETE RESTRICT,
    reference_instant TIMESTAMP(6) WITH TIME ZONE NOT NULL CHECK (isfinite(reference_instant)),
    base_elapsed_seconds BIGINT NOT NULL CHECK (base_elapsed_seconds >= 0),
    base_elapsed_nanos INTEGER NOT NULL CHECK (base_elapsed_nanos BETWEEN 0 AND 999999999),
    start_date_time TIMESTAMP(6) WITHOUT TIME ZONE NOT NULL CHECK (isfinite(start_date_time)),
    real_day_nanos BIGINT NOT NULL CHECK (real_day_nanos BETWEEN 1000000000 AND 31536000000000000),
    scale_version BIGINT NOT NULL CHECK (scale_version > 0)
);
