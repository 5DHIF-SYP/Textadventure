package at.htl.textadventure.application.session;

import at.htl.textadventure.config.PlayerSessionProperties;
import at.htl.textadventure.domain.player.PlayerIdentity;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.concurrent.Semaphore;

import static at.htl.textadventure.application.session.SessionLoginException.Reason.*;

@Service
public class PlayerSessionService {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(PlayerSessionService.class);
    // Exactly the canonical unpadded base64url representation of 32 bytes.
    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_-]{42}[AEIMQUYcgkosw048]");
    private static final Pattern SCHOOL_USERNAME = Pattern.compile("[\\p{L}\\p{N}_.-]{1,64}");
    private static final Duration GUEST_TTL = Duration.ofHours(4);
    private static final Set<String> SCHOOL_ADMINS = Set.of("sneeld22", "trelud22");
    private final SecureRandom random = new SecureRandom();
    private final PlayerSessionStore store;
    private final Clock clock;
    private final PlayerSessionProperties properties;
    private final Semaphore schoolBinds = new Semaphore(8);

    public PlayerSessionService(PlayerSessionStore store, Clock clock, PlayerSessionProperties properties) {
        this.store = store;
        this.clock = clock;
        this.properties = properties;
    }

    public IssuedPlayerSession create(String playerName) {
        var player = newPlayer(playerName);
        var credential = issue(properties.ttl().compareTo(GUEST_TTL) < 0 ? properties.ttl() : GUEST_TTL);
        store.create(player, hash(credential.token()), credential.createdAt(), credential.expiresAt());
        return issued(player, credential, false);
    }

    public IssuedPlayerSession signIn(SchoolDirectory directory, String username, String password, String playerName) {
        if (username == null || !SCHOOL_USERNAME.matcher(username.strip()).matches()
                || password == null || password.isEmpty() || password.length() > 1024 || password.indexOf(0) >= 0) {
            throw new SessionLoginException(INVALID_CREDENTIALS);
        }
        var candidate = playerName == null ? null : newPlayer(playerName);
        if (!schoolBinds.tryAcquire()) throw new SessionLoginException(TOO_MANY_LOGIN_ATTEMPTS);
        String accountKey;
        try {
            accountKey = directory.authenticate(username.strip(), password);
        } finally {
            schoolBinds.release();
        }
        var credential = issue(properties.ttl());
        boolean admin = SCHOOL_ADMINS.contains(username.strip().toLowerCase(Locale.ROOT));
        var player = store.signIn(accountKey, candidate, hash(credential.token()), credential.createdAt(),
                credential.expiresAt(), admin);
        return issued(player, credential, admin);
    }

    private PlayerIdentity newPlayer(String playerName) {
        if (playerName == null || playerName.length() > 64 || playerName.isBlank()
                || playerName.codePoints().anyMatch(Character::isISOControl)) {
            throw new InvalidPlayerNameException();
        }
        return new PlayerIdentity(UUID.randomUUID(), playerName.strip());
    }

    private record Credential(String token, Instant createdAt, Instant expiresAt) { }

    private Credential issue(Duration ttl) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        // PostgreSQL timestamptz has microsecond precision; return the same expiry that is persisted.
        var now = clock.instant().truncatedTo(ChronoUnit.MICROS);
        return new Credential(token, now, now.plus(ttl).truncatedTo(ChronoUnit.MICROS));
    }

    private IssuedPlayerSession issued(PlayerIdentity player, Credential credential, boolean admin) {
        LOG.info("session.created playerId={} expiresAt={}", player.id(), credential.expiresAt());
        return new IssuedPlayerSession(player, credential.token(), credential.expiresAt(), admin);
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
