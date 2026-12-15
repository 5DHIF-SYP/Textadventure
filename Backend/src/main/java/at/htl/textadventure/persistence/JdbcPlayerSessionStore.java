package at.htl.textadventure.persistence;

import at.htl.textadventure.application.session.PlayerSessionStore;
import at.htl.textadventure.application.session.SessionLoginException;
import at.htl.textadventure.application.session.StoredPlayerSession;
import at.htl.textadventure.domain.player.PlayerIdentity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static at.htl.textadventure.application.session.SessionLoginException.Reason.*;

/** PostgreSQL owns stable identities and token hashes across application restarts. */
@Repository
public class JdbcPlayerSessionStore implements PlayerSessionStore {

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final Clock clock;

    public JdbcPlayerSessionStore(JdbcTemplate jdbc, TransactionTemplate transactions, Clock clock) {
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.clock = clock;
    }

    @Override
    public void create(PlayerIdentity player, String tokenHash, Instant createdAt, Instant expiresAt) {
        transactions.executeWithoutResult(status -> {
            retireExpiredName(player.playerName(), createdAt);
            int inserted = jdbc.update("""
                    INSERT INTO player_identity (id, player_name, account_kind, guest_expires_at)
                    VALUES (?, ?, 'GUEST', ?) ON CONFLICT DO NOTHING
                    """, player.id(), player.playerName(), Timestamp.from(expiresAt));
            if (inserted == 0) throw new SessionLoginException(PLAYER_NAME_TAKEN);
            insertSession(player, tokenHash, createdAt, expiresAt, false);
        });
    }

    @Override
    public PlayerIdentity signIn(String accountKey, PlayerIdentity candidate, String tokenHash, Instant createdAt,
                                 Instant expiresAt, boolean admin) {
        return transactions.execute(status -> {
            var existing = schoolPlayer(accountKey);
            if (existing.isEmpty()) {
                if (candidate == null) throw new SessionLoginException(PLAYER_NAME_REQUIRED);
                retireExpiredName(candidate.playerName(), createdAt);
                int inserted = jdbc.update("""
                        INSERT INTO player_identity (id, player_name, account_kind, school_account_key)
                        VALUES (?, ?, 'SCHOOL', ?) ON CONFLICT DO NOTHING
                        """, candidate.id(), candidate.playerName(), accountKey);
                existing = inserted == 1 ? Optional.of(candidate) : schoolPlayer(accountKey);
            }
            var player = existing.orElseThrow(() -> new SessionLoginException(PLAYER_NAME_TAKEN));
            insertSession(player, tokenHash, createdAt, expiresAt, admin);
            return player;
        });
    }

    private void retireExpiredName(String playerName, Instant now) {
        jdbc.update("""
                UPDATE player_identity SET guest_retired_at = guest_expires_at
                WHERE account_kind = 'GUEST' AND guest_retired_at IS NULL AND guest_expires_at <= ?
                  AND lower(normalize(player_name)) = lower(normalize(?))
                """, Timestamp.from(now), playerName);
    }

    private Optional<PlayerIdentity> schoolPlayer(String accountKey) {
        return jdbc.query("SELECT id, player_name FROM player_identity WHERE school_account_key = ?",
                (result, row) -> new PlayerIdentity(result.getObject("id", UUID.class), result.getString("player_name")),
                accountKey).stream().findFirst();
    }

    private void insertSession(PlayerIdentity player, String tokenHash, Instant createdAt, Instant expiresAt, boolean admin) {
        jdbc.update("""
                INSERT INTO player_session (token_hash, player_id, created_at, expires_at, admin)
                VALUES (?, ?, ?, ?, ?)
                """, tokenHash, player.id(), Timestamp.from(createdAt), Timestamp.from(expiresAt), admin);
    }

    @Override
    public Optional<StoredPlayerSession> findByTokenHash(String tokenHash) {
        // Expiry is checked by the application service with its injectable Clock.
        return jdbc.query("""
                        SELECT p.id, p.player_name, s.expires_at, (s.admin AND p.account_kind = 'SCHOOL') AS admin
                        FROM player_session s JOIN player_identity p ON p.id = s.player_id
                        WHERE s.token_hash = ? AND p.account_kind <> 'LEGACY' AND p.guest_retired_at IS NULL
                        """, (result, rowNumber) -> new StoredPlayerSession(
                        new PlayerIdentity(result.getObject("id", UUID.class), result.getString("player_name")),
                        result.getTimestamp("expires_at").toInstant(), result.getBoolean("admin")), tokenHash)
                .stream().findFirst();
    }

    @Override
    public void revoke(String tokenHash) {
        transactions.executeWithoutResult(status -> {
            jdbc.update("""
                    UPDATE player_identity p SET guest_retired_at = ?
                    FROM player_session s WHERE s.player_id = p.id AND s.token_hash = ?
                      AND p.account_kind = 'GUEST' AND p.guest_retired_at IS NULL
                    """, Timestamp.from(clock.instant()), tokenHash);
            jdbc.update("DELETE FROM player_session WHERE token_hash = ?", tokenHash);
        });
    }
}
