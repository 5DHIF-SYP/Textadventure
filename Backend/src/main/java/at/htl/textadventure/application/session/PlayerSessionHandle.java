package at.htl.textadventure.application.session;

import com.fasterxml.jackson.annotation.JsonIgnoreType;
import java.util.UUID;

/** Internal long-lived request identity; never an HTTP DTO or bearer credential. */
@JsonIgnoreType
public final class PlayerSessionHandle {
    private final UUID playerId;
    private final String tokenHash;

    PlayerSessionHandle(UUID playerId, String tokenHash) {
        this.playerId = playerId;
        this.tokenHash = tokenHash;
    }

    public UUID playerId() { return playerId; }
    String tokenHash() { return tokenHash; }

    @Override
    public String toString() { return "PlayerSessionHandle[REDACTED]"; }
}
