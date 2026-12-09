package at.htl.textadventure.application;

import org.springframework.stereotype.Component;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/** Tracks players with at least one active realtime connection on this server instance. */
@Component
public class PlayerPresence {
    private final ConcurrentHashMap<UUID, AtomicInteger> connections = new ConcurrentHashMap<>();

    public void connected(UUID playerId) {
        connections.compute(playerId, (ignored, count) -> {
            if (count == null) return new AtomicInteger(1);
            count.incrementAndGet();
            return count;
        });
    }

    public void disconnected(UUID playerId) {
        connections.computeIfPresent(playerId, (ignored, count) -> count.decrementAndGet() == 0 ? null : count);
    }

    public Set<UUID> activePlayerIds() { return Set.copyOf(connections.keySet()); }
}
