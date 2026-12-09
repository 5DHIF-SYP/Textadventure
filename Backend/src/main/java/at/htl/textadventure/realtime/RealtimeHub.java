package at.htl.textadventure.realtime;

import at.htl.textadventure.application.session.PlayerSessionHandle;
import at.htl.textadventure.application.session.PlayerSessionService;
import at.htl.textadventure.application.PlayerPresence;
import at.htl.textadventure.config.RealtimeProperties;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executor;

/** Instance-local, bounded connection registry. Network writes run only on the delivery executor. */
public class RealtimeHub implements CommittedNotificationSink, AutoCloseable {
    private final PlayerSessionService sessions;
    private final PlayerPresence presence;
    private final Clock clock;
    private final RealtimeProperties properties;
    private final Executor executor;
    private final Executor closeExecutor;
    private final Map<UUID, Connection> connections = new HashMap<>();
    private int closing;
    private boolean stopped;

    public RealtimeHub(PlayerSessionService sessions, PlayerPresence presence, Clock clock, RealtimeProperties properties,
                       Executor executor, Executor closeExecutor) {
        this.sessions = sessions;
        this.presence = presence;
        this.clock = clock;
        this.properties = properties;
        this.executor = executor;
        this.closeExecutor = closeExecutor;
    }

    public UUID subscribe(PlayerSessionHandle handle, RealtimeClient client) {
        var authorized = sessions.revalidate(handle);
        var connection = new Connection(handle, client, clock.instant().plus(properties.maxConnectionAge()), authorized.expiresAt());
        // Queue resync before publication can observe the connection. The initial drain is
        // already reserved so a concurrent publisher can only append behind this frame.
        connection.pending.add(new Message("resync-required", UUID.randomUUID()));
        connection.running = true;
        synchronized (connections) {
            long own = connections.values().stream().filter(c -> c.handle.playerId().equals(handle.playerId())).count();
            if (stopped || connections.size() + closing >= properties.maxConnections() || own >= properties.maxConnectionsPerPlayer()) {
                throw new RealtimeCapacityException();
            }
            connections.put(connection.id, connection);
            presence.connected(handle.playerId());
        }
        try { executor.execute(() -> drain(connection)); }
        catch (RuntimeException rejected) {
            unsubscribe(connection.id);
            throw new RealtimeCapacityException();
        }
        return connection.id;
    }

    @Override public void enqueue(CommittedNotification notification) {
        var recipients = snapshot().stream()
                .filter(connection -> notification.affectedPlayerIds().contains(connection.handle.playerId())).toList();
        // Even slow-consumer completion must stay off the committing thread. Capture the
        // audience now so a newly opened connection cannot receive an older publication.
        if (!recipients.isEmpty()) {
            executor.execute(() -> recipients.forEach(connection -> {
                offer(connection, new Message("state-changed", notification.notificationId()));
            }));
        }
    }

    /** Transport heartbeat/expiry maintenance, never game scheduling or a gameplay producer. */
    public void maintain() {
        Instant now = clock.instant();
        for (var connection : snapshot()) {
            if (!now.isBefore(connection.endsAt) || !now.isBefore(connection.expiresAt)) {
                unsubscribe(connection.id);
            } else {
                offer(connection, new Message(null, null));
            }
        }
    }

    private boolean offer(Connection connection, Message message) {
        boolean schedule = false;
        boolean overflow;
        synchronized (connection) {
            if (connection.closed) { return false; }
            overflow = connection.pending.size() >= properties.pendingMessages();
            if (!overflow) {
                connection.pending.add(message);
                if (!connection.running) { connection.running = true; schedule = true; }
            }
        }
        if (overflow) { unsubscribe(connection.id); return false; }
        if (schedule) {
            try { executor.execute(() -> drain(connection)); }
            catch (RuntimeException rejected) { unsubscribe(connection.id); return false; }
        }
        return true;
    }

    private void drain(Connection connection) {
        while (true) {
            Message message;
            synchronized (connection) {
                if (connection.closed) { return; }
                message = connection.pending.poll();
                if (message == null) { connection.running = false; return; }
            }
            try {
                // Re-read persistent authorization immediately before each frame or heartbeat.
                sessions.revalidate(connection.handle);
                if (!clock.instant().isBefore(connection.endsAt) || connection.closed) {
                    unsubscribe(connection.id);
                    return;
                }
                if (message.type == null) { connection.client.heartbeat(); }
                else {
                    connection.sequence = Math.incrementExact(connection.sequence);
                    connection.client.send(new RealtimeEnvelope(1, connection.id, connection.sequence,
                            message.type, message.notificationId, clock.instant()));
                }
            } catch (Exception disconnectedOrUnauthorized) {
                unsubscribe(connection.id);
                return;
            }
        }
    }

    public void unsubscribe(UUID streamId) {
        Connection connection;
        synchronized (connections) {
            connection = connections.remove(streamId);
            if (connection != null) { closing++; presence.disconnected(connection.handle.playerId()); }
        }
        if (connection != null) {
            synchronized (connection) { connection.closed = true; connection.pending.clear(); }
            try {
                closeExecutor.execute(() -> {
                    try { connection.client.close(); } catch (RuntimeException ignored) { /* Already disconnected. */ }
                    finally { synchronized (connections) { closing--; } }
                });
            } catch (RuntimeException rejected) {
                // Fail closed: retain the capacity reservation; servlet timeout remains a fallback.
                // Never block maintenance or a transaction callback on a socket completion.
            }
        }
    }

    private ArrayList<Connection> snapshot() {
        synchronized (connections) { return new ArrayList<>(connections.values()); }
    }

    int connectionCount() { synchronized (connections) { return connections.size(); } }

    @Override public void close() {
        synchronized (connections) { stopped = true; }
        for (var connection : snapshot()) { unsubscribe(connection.id); }
    }

    private record Message(String type, UUID notificationId) { }

    private static final class Connection {
        private final UUID id = UUID.randomUUID();
        private final PlayerSessionHandle handle;
        private final RealtimeClient client;
        private final Instant endsAt;
        private final Instant expiresAt;
        private final ArrayDeque<Message> pending = new ArrayDeque<>();
        private volatile boolean closed;
        private boolean running;
        private long sequence;
        private Connection(PlayerSessionHandle handle, RealtimeClient client, Instant endsAt, Instant expiresAt) {
            this.handle = handle; this.client = client; this.endsAt = endsAt; this.expiresAt = expiresAt;
        }
    }
}
