package at.htl.textadventure.application.session;

import at.htl.textadventure.config.PlayerSessionProperties;
import at.htl.textadventure.domain.player.PlayerIdentity;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class PlayerSessionService {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(PlayerSessionService.class);
    // Exactly the canonical unpadded base64url representation of 32 bytes.
    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_-]{42}[AEIMQUYcgkosw048]");
    private final SecureRandom random = new SecureRandom();
    private final PlayerSessionStore store;
    private final Clock clock;
    private final PlayerSessionProperties properties;

    public PlayerSessionService(PlayerSessionStore store, Clock clock, PlayerSessionProperties properties) {
        this.store = store;
        this.clock = clock;
        this.properties = properties;
    }

    public IssuedPlayerSession create(String playerName) {
        if (playerName == null || playerName.length() > 64 || playerName.isBlank()
                || playerName.codePoints().anyMatch(Character::isISOControl)) {
            throw new InvalidPlayerNameException();
        }
        var player = new PlayerIdentity(UUID.randomUUID(), playerName.strip());
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        // PostgreSQL timestamptz has microsecond precision; return the same expiry that is persisted.
        var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        var expiresAt = now.plus(properties.ttl()).truncatedTo(ChronoUnit.MICROS);
        store.create(player, hash(token), now, expiresAt);
        LOG.info("session.created playerId={} expiresAt={}", player.id(), expiresAt);
        return new IssuedPlayerSession(player, token, expiresAt);
    }

    /** Re-checks persistence and absolute expiry on every call, including reconnects. */
    public StoredPlayerSession authenticate(String token) {
        var session = authenticateHash(validatedHash(token));
        LOG.debug("session.authenticated playerId={}", session.player().id());
        return session;
    }

    public PlayerSessionHandle openHandle(String token) {
        String tokenHash = validatedHash(token);
        var session = authenticateHash(tokenHash);
        return new PlayerSessionHandle(session.player().id(), tokenHash);
    }

    /** Re-read persistence on every delivery/heartbeat; revocation and expiry take effect. */
    public StoredPlayerSession revalidate(PlayerSessionHandle handle) {
        if (handle == null) { throw new InvalidPlayerSessionException(); }
        var session = authenticateHash(handle.tokenHash());
        if (!session.player().id().equals(handle.playerId())) { throw new InvalidPlayerSessionException(); }
        return session;
    }

    private StoredPlayerSession authenticateHash(String tokenHash) {
        var session = store.findByTokenHash(tokenHash)
                .orElseThrow(InvalidPlayerSessionException::new);
        if (!clock.instant().isBefore(session.expiresAt())) {
            throw new InvalidPlayerSessionException();
        }
        return session;
    }

    public void revoke(String token) {
        var session = authenticate(token);
        store.revoke(validatedHash(token));
        LOG.info("session.revoked playerId={}", session.player().id());
    }

    private String validatedHash(String token) {
        if (token == null || !TOKEN.matcher(token).matches()) {
            throw new InvalidPlayerSessionException();
        }
        return hash(token);
    }

    private String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is required by the Java platform.", ex);
        }
    }
}
