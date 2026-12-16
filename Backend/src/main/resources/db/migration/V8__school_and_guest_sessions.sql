-- E10-05: retire the name-only accounts. The backend returns held items under the world lock
-- before removing their saved data.
ALTER TABLE player_identity
    ADD COLUMN account_kind TEXT NOT NULL DEFAULT 'LEGACY',
    ADD COLUMN school_account_key VARCHAR(64) UNIQUE,
    ADD COLUMN guest_expires_at TIMESTAMPTZ,
    ADD COLUMN guest_retired_at TIMESTAMPTZ,
    ADD CONSTRAINT player_identity_account_valid CHECK (
        (account_kind = 'SCHOOL' AND school_account_key IS NOT NULL AND school_account_key ~ '^[0-9a-f]{64}$'
            AND guest_expires_at IS NULL AND guest_retired_at IS NULL)
        OR (account_kind = 'GUEST' AND school_account_key IS NULL AND guest_expires_at IS NOT NULL)
        OR (account_kind = 'LEGACY' AND school_account_key IS NULL
            AND guest_expires_at IS NULL AND guest_retired_at IS NULL)
    );

CREATE UNIQUE INDEX player_identity_active_name_idx
    ON player_identity (lower(normalize(player_name)))
    WHERE account_kind <> 'LEGACY' AND guest_retired_at IS NULL;

CREATE INDEX player_identity_guest_expiry_idx ON player_identity (guest_expires_at)
    WHERE account_kind = 'GUEST' AND guest_retired_at IS NULL;
CREATE INDEX player_identity_guest_retirement_idx ON player_identity (guest_retired_at)
    WHERE guest_retired_at IS NOT NULL;

ALTER TABLE player_identity ALTER COLUMN account_kind DROP DEFAULT;
DELETE FROM player_session;
