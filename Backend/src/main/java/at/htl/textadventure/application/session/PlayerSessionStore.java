package at.htl.textadventure.application.session;

import at.htl.textadventure.domain.player.PlayerIdentity;

import java.time.Instant;
import java.util.Optional;

/** Persistence boundary agreed with the persistence developer; never receives raw tokens. */
public interface PlayerSessionStore {
    /** Atomically creates a guest identity and its only session. */
    void create(PlayerIdentity player, String tokenHash, Instant createdAt, Instant expiresAt);

    PlayerIdentity signIn(String accountKey, PlayerIdentity candidate, String tokenHash, Instant createdAt,
                          Instant expiresAt, boolean admin);

    Optional<StoredPlayerSession> findByTokenHash(String tokenHash);

    /** Idempotently removes this credential, preserving the player and all associated state. */
    void revoke(String tokenHash);
}
