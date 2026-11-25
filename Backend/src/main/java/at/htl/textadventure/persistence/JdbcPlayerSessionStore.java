package at.htl.textadventure.persistence;

import at.htl.textadventure.application.session.PlayerSessionStore;
import at.htl.textadventure.application.session.StoredPlayerSession;
import at.htl.textadventure.domain.player.PlayerIdentity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** PostgreSQL owns stable identities and token hashes across application restarts. */
@Repository
public class JdbcPlayerSessionStore implements PlayerSessionStore {

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;

    public JdbcPlayerSessionStore(JdbcTemplate jdbc, TransactionTemplate transactions) {
        this.jdbc = jdbc;
        this.transactions = transactions;
    }

    @Override
    public void create(PlayerIdentity player, String tokenHash, Instant createdAt, Instant expiresAt) {
        transactions.executeWithoutResult(status -> {
            jdbc.update("INSERT INTO player_identity (id, player_name) VALUES (?, ?)",
                    player.id(), player.playerName());
            jdbc.update("""
                    INSERT INTO player_session (token_hash, player_id, created_at, expires_at)
                    VALUES (?, ?, ?, ?)
                    """, tokenHash, player.id(), Timestamp.from(createdAt), Timestamp.from(expiresAt));
        });
    }

    @Override
    public Optional<StoredPlayerSession> findByTokenHash(String tokenHash) {
        // Expiry is checked by the application service with its injectable Clock.
        return jdbc.query("""
                        SELECT p.id, p.player_name, s.expires_at
                        FROM player_session s JOIN player_identity p ON p.id = s.player_id
                        WHERE s.token_hash = ?
                        """, (result, rowNumber) -> new StoredPlayerSession(
                        new PlayerIdentity(result.getObject("id", UUID.class), result.getString("player_name")),
                        result.getTimestamp("expires_at").toInstant()), tokenHash)
                .stream().findFirst();
    }

    @Override
    public void revoke(String tokenHash) {
        // Revocation leaves the player's saved identity and future gameplay rows intact.
        jdbc.update("DELETE FROM player_session WHERE token_hash = ?", tokenHash);
    }
}
