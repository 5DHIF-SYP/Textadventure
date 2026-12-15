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
import at.htl.textadventure.logging.LogContext;
import at.htl.textadventure.logging.SafeLog;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Instance-local, bounded connection registry. Network writes run only on the delivery executor. */
public class RealtimeHub implements CommittedNotificationSink, AutoCloseable {
    private static final Logger LOG = LoggerFactory.getLogger(RealtimeHub.class);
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
                LOG.warn("realtime.subscription_rejected code=CAPACITY playerId={}", handle.playerId());
                throw new RealtimeCapacityException();
            }
            connections.put(connection.id, connection);
            presence.connected(handle.playerId());
        }
        try { executor.execute(() -> drain(connection)); }
        catch (RuntimeException rejected) {
            LOG.warn("realtime.dispatch_rejected streamId={}", connection.id, SafeLog.exception(rejected));
            unsubscribe(connection.id, "dispatch_rejected");
            throw new RealtimeCapacityException();
        }
        LOG.info("realtime.subscribed streamId={} playerId={}", connection.id, handle.playerId());
        return connection.id;
    }

    @Override public void enqueue(CommittedNotification notification) {
        var recipients = snapshot().stream()
                .filter(connection -> notification.affectedPlayerIds().contains(connection.handle.playerId())).toList();
        // Even slow-consumer completion must stay off the committing thread. Capture the
        // audience now so a newly opened connection cannot receive an older publication.
        if (!recipients.isEmpty()) {
            var context = LogContext.snapshot();
            executor.execute(() -> {
                try (var ignored = LogContext.restore(context)) {
                    LOG.debug("realtime.fanout notificationId={} connections={}", notification.notificationId(), recipients.size());
                    recipients.forEach(connection -> offer(connection, new Message("state-changed", notification.notificationId())));
                }
            });
        }
    }

    /** Transport heartbeat/expiry maintenance, never game scheduling or a gameplay producer. */
    public void maintain() {
        Instant now = clock.instant();
        for (var connection : snapshot()) {
            if (!now.isBefore(connection.endsAt) || !now.isBefore(connection.expiresAt)) {
                unsubscribe(connection.id, "expired");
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
        if (overflow) {
            LOG.warn("realtime.queue_full streamId={} resyncRequired=true", connection.id);
            unsubscribe(connection.id, "queue_full"); return false;
        }
        if (schedule) {
            try { executor.execute(() -> drain(connection)); }
            catch (RuntimeException rejected) {
                LOG.warn("realtime.dispatch_rejected streamId={}", connection.id, SafeLog.exception(rejected));
                unsubscribe(connection.id, "dispatch_rejected"); return false;
            }
        }
        return true;
    }

    private void drain(Connection connection) {
        try (var ignored = LogContext.restore(connection.context)) {
            drainMessages(connection);
        }
    }

    private void drainMessages(Connection connection) {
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
                    unsubscribe(connection.id, "expired");
                    return;
                }
                if (message.type == null) { connection.client.heartbeat(); }
                else {
                    connection.sequence = Math.incrementExact(connection.sequence);
                    connection.client.send(new RealtimeEnvelope(1, connection.id, connection.sequence,
                            message.type, message.notificationId, clock.instant()));
                    LOG.debug("realtime.frame_sent streamId={} notificationId={} sequence={} type={}",
                            connection.id, message.notificationId, connection.sequence, message.type);
                }
            } catch (Exception disconnectedOrUnauthorized) {
                if (disconnectedOrUnauthorized instanceof java.io.IOException
                        || disconnectedOrUnauthorized instanceof at.htl.textadventure.application.session.InvalidPlayerSessionException) {
                    LOG.debug("realtime.delivery_stopped streamId={} type={}", connection.id,
                            disconnectedOrUnauthorized.getClass().getSimpleName());
                } else {
                    LOG.error("realtime.delivery_failed streamId={}", connection.id, SafeLog.exception(disconnectedOrUnauthorized));
                }
                unsubscribe(connection.id, "delivery_stopped");
                return;
            }
        }
    }

    public void unsubscribe(UUID streamId) {
        unsubscribe(streamId, "client_closed");
    }

    private void unsubscribe(UUID streamId, String reason) {
        Connection connection;
        synchronized (connections) {
            connection = connections.remove(streamId);
            if (connection != null) { closing++; presence.disconnected(connection.handle.playerId()); }
        }
        if (connection != null) {
            LOG.info("realtime.unsubscribed streamId={} playerId={} reason={}", streamId, connection.handle.playerId(), reason);
            synchronized (connection) { connection.closed = true; connection.pending.clear(); }
            try {
                closeExecutor.execute(() -> {
                    try (var ignored = LogContext.restore(connection.context)) { connection.client.close(); }
                    catch (RuntimeException failure) {
                        LOG.debug("realtime.close_failed streamId={} type={}", streamId, failure.getClass().getSimpleName());
                    }
                    finally { synchronized (connections) { closing--; } }
                });
            } catch (RuntimeException rejected) {
                LOG.warn("realtime.close_dispatch_rejected streamId={}", streamId, SafeLog.exception(rejected));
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
        private final Map<String, String> context = LogContext.snapshot();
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
