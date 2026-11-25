package at.htl.textadventure.application.session;

import at.htl.textadventure.domain.player.PlayerIdentity;

import java.time.Instant;
import java.util.Optional;

/** Persistence boundary agreed with the persistence developer; never receives raw tokens. */
public interface PlayerSessionStore {
    /** Atomically creates a new identity and its session. Never updates existing players or game state. */
    void create(PlayerIdentity player, String tokenHash, Instant createdAt, Instant expiresAt);

    Optional<StoredPlayerSession> findByTokenHash(String tokenHash);

    /** Idempotently removes this credential, preserving the player and all associated state. */
    void revoke(String tokenHash);
}
