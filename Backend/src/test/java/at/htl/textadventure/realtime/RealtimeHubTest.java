package at.htl.textadventure.realtime;

import at.htl.textadventure.application.session.*;
import at.htl.textadventure.application.PlayerPresence;
import at.htl.textadventure.config.PlayerSessionProperties;
import at.htl.textadventure.config.RealtimeProperties;
import at.htl.textadventure.domain.player.PlayerIdentity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.io.IOException;
import java.time.*;
import java.util.*;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.RejectedExecutionException;
import static org.assertj.core.api.Assertions.*;

/** E10-01/E10-04/E10-07/E13-08: fixtures only; no gameplay producers. */
class RealtimeHubTest {
    private final MemoryStore store = new MemoryStore();
    private final MutableClock clock = new MutableClock();
    private final PlayerSessionService sessions = new PlayerSessionService(store, clock, new PlayerSessionProperties(Duration.ofDays(1)));
    private final ManualExecutor executor = new ManualExecutor();
    private final PlayerPresence presence = new PlayerPresence();
    private RealtimeHub hub;
    private PlayerSessionHandle alice;
    private PlayerSessionHandle bob;

    @Test void workerLogsKeepStreamContextAndRestoreReusedThreads() {
        try (var logs = new at.htl.textadventure.logging.RecordedLogs()) {
            UUID stream;
            try (var ignored = at.htl.textadventure.logging.LogContext.restore(Map.of("requestId", "subscription-request"))) {
                stream = hub.subscribe(alice, new Client());
            }
            try (var ignored = at.htl.textadventure.logging.LogContext.restore(Map.of("requestId", "other-request"))) {
                executor.runAll();
                assertThat(org.slf4j.MDC.get("requestId")).isEqualTo("other-request");
            }
            assertThat(logs.events("realtime.frame_sent")).singleElement().satisfies(event -> {
                assertThat(event.getMDCPropertyMap()).containsEntry("requestId", "subscription-request");
                assertThat(event.getFormattedMessage()).contains("streamId=" + stream);
            });
            assertThat(at.htl.textadventure.logging.LogContext.snapshot()).isEmpty();
        }
    }

    @BeforeEach void prepare() {
        hub = new RealtimeHub(sessions, presence, clock, props(32), executor, executor);
        alice = sessions.openHandle(sessions.create("Same name").token());
        bob = sessions.openHandle(sessions.create("Same name").token());
    }
    private RealtimeProperties props(int pending) {
        return new RealtimeProperties(Duration.ofSeconds(15), Duration.ofSeconds(60), 8, 2, pending);
    }
    @Test void deliveryIsIsolatedAndOrderedForMultipleConnectionsPerPlayer() {
        var a = new Client(); var a2 = new Client(); var b = new Client();
        UUID stream = hub.subscribe(alice, a);
        hub.subscribe(alice, a2); hub.subscribe(bob, b);
        assertThat(a.messages).isEmpty(); // No caller/transaction-thread socket writes.
        executor.runAll();
        assertThat(a.messages.getFirst().type()).isEqualTo("resync-required");
        var first = new CommittedNotification(UUID.randomUUID(), Set.of(alice.playerId()));
        hub.enqueue(first);
        var second = new CommittedNotification(UUID.randomUUID(), Set.of(alice.playerId(), bob.playerId()));
        hub.enqueue(second);
        assertThat(a.messages).hasSize(1);
        executor.runAll();
        assertThat(a.messages).extracting(RealtimeEnvelope::sequence).containsExactly(1L, 2L, 3L);
        assertThat(a.messages).allSatisfy(message -> {
            assertThat(message.protocolVersion()).isEqualTo(1);
            assertThat(message.streamId()).isEqualTo(stream);
        });
        assertThat(a.messages.get(1).notificationId()).isEqualTo(first.notificationId());
        assertThat(a2.messages).hasSize(3);
        assertThat(b.messages).hasSize(2);
        assertThat(b.messages.get(1).notificationId()).isEqualTo(second.notificationId());
    }
    @Test void everyReconnectStartsANewStreamWithResynchronization() {
        var first = new Client(); UUID previous = hub.subscribe(alice, first); executor.runAll();
        hub.unsubscribe(previous);
        hub.enqueue(new CommittedNotification(UUID.randomUUID(), Set.of(alice.playerId())));
        var returning = new Client(); UUID next = hub.subscribe(alice, returning); executor.runAll();
        assertThat(next).isNotEqualTo(previous);
        assertThat(first.closed).isTrue();
        assertThat(returning.messages).hasSize(1);
        assertThat(returning.messages.getFirst().sequence()).isEqualTo(1);
        assertThat(returning.messages.getFirst().type()).isEqualTo("resync-required");
    }
    @Test void publicationAtRegistrationCannotOvertakeInitialResync() {
        var notification = new CommittedNotification(UUID.randomUUID(), Set.of(alice.playerId()));
        // Test-only interception makes the old registration/publication race deterministic:
        // publish at the instant registration becomes visible, before subscribe schedules output.
        Map<UUID, Object> observedRegistry = new HashMap<>() {
            @Override public Object put(UUID id, Object connection) {
                Object previous = super.put(id, connection);
                hub.enqueue(notification); executor.runAll();
                return previous;
            }
        };
        ReflectionTestUtils.setField(hub, "connections", observedRegistry);
        var client = new Client(); hub.subscribe(alice, client); executor.runAll();
        assertThat(client.messages).extracting(RealtimeEnvelope::type).containsExactly("resync-required", "state-changed");
        assertThat(client.messages).extracting(RealtimeEnvelope::sequence).containsExactly(1L, 2L);
    }
    @Test void revokedSessionCannotReceiveQueuedDataOrHeartbeats() {
        var a = new Client(); var b = new Client();
        hub.subscribe(alice, a); hub.subscribe(bob, b); executor.runAll();
        store.rows.entrySet().removeIf(entry -> entry.getValue().player().id().equals(alice.playerId()));
        hub.enqueue(new CommittedNotification(UUID.randomUUID(), Set.of(alice.playerId(), bob.playerId())));
        hub.maintain(); executor.runAll();
        assertThat(a.messages).hasSize(1); assertThat(a.heartbeats).isZero(); assertThat(a.closed).isTrue();
        assertThat(b.messages).hasSize(2); assertThat(b.heartbeats).isEqualTo(1);
        assertThat(hub.connectionCount()).isEqualTo(1);
        assertThatThrownBy(() -> hub.subscribe(alice, new Client())).isInstanceOf(InvalidPlayerSessionException.class);
    }
    @Test void newServerInstanceRequiresResyncAndRetainsNoOldNotifications() {
        var previous = new Client(); UUID oldStream = hub.subscribe(alice, previous); executor.runAll();
        hub.enqueue(new CommittedNotification(UUID.randomUUID(), Set.of(alice.playerId())));
        hub.close();
        hub = new RealtimeHub(sessions, presence, clock, props(32), executor, executor);
        var returning = new Client(); hub.subscribe(alice, returning); executor.runAll();
        assertThat(previous.closed).isTrue();
        assertThat(returning.messages).hasSize(1);
        assertThat(returning.messages.getFirst().streamId()).isNotEqualTo(oldStream);
        assertThat(returning.messages.getFirst().type()).isEqualTo("resync-required");
        assertThat(returning.messages.getFirst().sequence()).isEqualTo(1);
    }
    @Test void expiryAndBoundedConnectionAgeCloseStreamsWithoutMutatingSessions() {
        var a = new Client(); hub.subscribe(alice, a); executor.runAll();
        clock.instant = clock.instant.plusSeconds(60);
        hub.maintain();
        executor.runAll();
        assertThat(a.closed).isTrue(); assertThat(hub.connectionCount()).isZero();
        assertThat(sessions.revalidate(alice).player().id()).isEqualTo(alice.playerId());
        var b = new Client(); hub.subscribe(bob, b); executor.runAll();
        clock.instant = clock.instant.plus(Duration.ofDays(1));
        hub.enqueue(new CommittedNotification(UUID.randomUUID(), Set.of(bob.playerId()))); executor.runAll();
        assertThat(b.closed).isTrue(); assertThat(b.messages).hasSize(1);
    }
    @Test void boundedQueuesDisconnectSlowConsumersAndReleaseCapacity() {
        hub = new RealtimeHub(sessions, presence, clock, props(2), executor, executor);
        var client = new Client(); hub.subscribe(alice, client);
        executor.runAll();
        hub.enqueue(new CommittedNotification(UUID.randomUUID(), Set.of(alice.playerId())));
        hub.enqueue(new CommittedNotification(UUID.randomUUID(), Set.of(alice.playerId())));
        hub.enqueue(new CommittedNotification(UUID.randomUUID(), Set.of(alice.playerId())));
        assertThat(client.closed).isFalse(); // Neither send nor close runs on a committing caller.
        executor.runAll();
        assertThat(client.closed).isTrue(); assertThat(hub.connectionCount()).isZero();
        assertThat(client.messages).hasSize(1);
        var reconnect = new Client(); hub.subscribe(alice, reconnect); executor.runAll();
        assertThat(reconnect.messages.getFirst().type()).isEqualTo("resync-required");
    }
    @Test void connectionLimitsAndRejectedExecutorsFailClosed() {
        hub.subscribe(alice, new Client()); hub.subscribe(alice, new Client());
        assertThatThrownBy(() -> hub.subscribe(alice, new Client())).isInstanceOf(RealtimeCapacityException.class);
        var rejected = new RealtimeHub(sessions, new PlayerPresence(), clock, props(2), runnable -> { throw new RejectedExecutionException(); }, executor);
        var client = new Client();
        assertThatThrownBy(() -> rejected.subscribe(bob, client)).isInstanceOf(RealtimeCapacityException.class);
        executor.runAll();
        assertThat(client.closed).isTrue(); assertThat(rejected.connectionCount()).isZero();
        var one = new RealtimeHub(sessions, new PlayerPresence(), clock,
                new RealtimeProperties(Duration.ofSeconds(15), Duration.ofSeconds(60), 1, 1, 2), executor, executor);
        one.subscribe(alice, new Client());
        assertThatThrownBy(() -> one.subscribe(bob, new Client())).isInstanceOf(RealtimeCapacityException.class);
    }
    @Test void ioFailureAndShutdownRemoveConnections() {
        var client = new Client(); client.fail = true;
        hub.subscribe(alice, client); executor.runAll();
        assertThat(client.closed).isTrue(); assertThat(hub.connectionCount()).isZero();
        assertThat(presence.activePlayerIds()).isEmpty();
        var b = new Client(); hub.subscribe(bob, b); executor.runAll(); hub.close(); executor.runAll();
        assertThat(b.closed).isTrue();
        assertThatThrownBy(() -> hub.subscribe(alice, new Client())).isInstanceOf(RealtimeCapacityException.class);
    }
    @Test void presenceCountsStreamsAndDropsPlayerOnlyAfterLastDisconnect() {
        UUID first = hub.subscribe(alice, new Client());
        UUID second = hub.subscribe(alice, new Client());
        assertThat(presence.activePlayerIds()).containsExactly(alice.playerId());
        hub.unsubscribe(first);
        assertThat(presence.activePlayerIds()).containsExactly(alice.playerId());
        hub.unsubscribe(second);
        assertThat(presence.activePlayerIds()).isEmpty();
    }
    @Test void blockedSocketCompletionCannotBlockMaintenanceOrReleaseGlobalCapacityEarly() throws Exception {
        var started = new CountDownLatch(1); var release = new CountDownLatch(1);
        try (var closer = Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().factory());
             var maintenance = Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().factory())) {
            hub = new RealtimeHub(sessions, new PlayerPresence(), clock,
                    new RealtimeProperties(Duration.ofSeconds(15), Duration.ofSeconds(60), 2, 1, 32), executor, closer);
            class BlockingClient extends Client {
                @Override public void close() {
                    started.countDown();
                    try { release.await(5, TimeUnit.SECONDS); }
                    catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
                    super.close();
                }
            }
            hub.subscribe(alice, new BlockingClient()); hub.subscribe(bob, new BlockingClient()); executor.runAll();
            clock.instant = clock.instant.plusSeconds(60);
            try {
                maintenance.submit(hub::maintain).get(2, TimeUnit.SECONDS);
                assertThat(started.await(2, TimeUnit.SECONDS)).isTrue();
                assertThat(hub.connectionCount()).isZero(); // Both evicted despite the first blocked close.
                assertThatThrownBy(() -> hub.subscribe(alice, new Client())).isInstanceOf(RealtimeCapacityException.class);
            } finally { release.countDown(); }
            closer.submit(() -> { }).get(2, TimeUnit.SECONDS);
            var returning = new Client(); hub.subscribe(alice, returning); executor.runAll();
            assertThat(returning.messages.getFirst().type()).isEqualTo("resync-required");
            hub.close();
        }
    }
    @Test void invalidLimitsAreRejected() {
        assertThatThrownBy(() -> new RealtimeProperties(Duration.ZERO, Duration.ofSeconds(60), 8, 2, 32)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RealtimeProperties(Duration.ofSeconds(15), Duration.ofSeconds(15), 8, 2, 32)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RealtimeProperties(Duration.ofSeconds(15), Duration.ofSeconds(60), 0, 2, 32)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RealtimeProperties(Duration.ofSeconds(15), Duration.ofSeconds(60), 8, 9, 32)).isInstanceOf(IllegalArgumentException.class);
    }
    private static class Client implements RealtimeClient {
        final List<RealtimeEnvelope> messages = new ArrayList<>(); int heartbeats; boolean closed; boolean fail;
        public void send(RealtimeEnvelope envelope) throws IOException { if (fail) throw new IOException("fixture disconnect"); messages.add(envelope); }
        public void heartbeat() { heartbeats++; }
        public void close() { closed = true; }
    }
    private static class ManualExecutor implements Executor {
        final Queue<Runnable> tasks = new ArrayDeque<>();
        public void execute(Runnable task) { tasks.add(task); }
        void runAll() { while (!tasks.isEmpty()) tasks.remove().run(); }
    }
    static class MutableClock extends Clock {
        Instant instant = Instant.parse("2026-11-25T12:00:00Z");
        public Instant instant() { return instant; }
        public ZoneId getZone() { return ZoneOffset.UTC; }
        public Clock withZone(ZoneId zone) { return Clock.fixed(instant, zone); }
    }
    static class MemoryStore implements PlayerSessionStore {
        final Map<String, StoredPlayerSession> rows = new java.util.concurrent.ConcurrentHashMap<>();
        public void create(PlayerIdentity player, String hash, Instant created, Instant expiry) { rows.put(hash, new StoredPlayerSession(player, expiry)); }
        public PlayerIdentity signIn(String account, PlayerIdentity candidate, String hash, Instant created, Instant expiry,
                                     boolean admin) {
            throw new UnsupportedOperationException();
        }
        public Optional<StoredPlayerSession> findByTokenHash(String hash) { return Optional.ofNullable(rows.get(hash)); }
        public void revoke(String hash) { rows.remove(hash); }
    }
}
