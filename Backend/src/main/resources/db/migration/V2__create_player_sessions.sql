-- E10-05 / NFR-07: identity and authentication metadata only; no gameplay state.
CREATE TABLE player_identity (
    id UUID PRIMARY KEY,
    player_name VARCHAR(64) NOT NULL,
    CONSTRAINT player_identity_name_valid CHECK (
        char_length(player_name) BETWEEN 1 AND 64
        AND player_name = btrim(player_name)
        AND player_name !~ '[[:cntrl:]]'
    )
);

-- Names deliberately are not unique and cannot authorize access to a player.
CREATE TABLE player_session (
    token_hash VARCHAR(64) PRIMARY KEY,
    player_id UUID NOT NULL REFERENCES player_identity(id) ON DELETE RESTRICT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT player_session_hash_valid CHECK (token_hash ~ '^[0-9a-f]{64}$'),
    CONSTRAINT player_session_expiry_valid CHECK (expires_at > created_at)
);

CREATE INDEX player_session_player_id_idx ON player_session(player_id);
