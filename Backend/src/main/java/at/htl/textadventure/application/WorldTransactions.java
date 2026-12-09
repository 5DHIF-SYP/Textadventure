package at.htl.textadventure.application;

import at.htl.textadventure.persistence.SharedWorld;
import at.htl.textadventure.persistence.SharedWorldRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.function.Function;
import at.htl.textadventure.logging.LogContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Transaction boundary for future engine calls; performs no parsing or game rules. */
@Service
public class WorldTransactions {
    private static final Logger LOG = LoggerFactory.getLogger(WorldTransactions.class);
    private final SharedWorldRepository worlds;

    public WorldTransactions(SharedWorldRepository worlds) {
        this.worlds = worlds;
    }

    /**
     * Serializes writes within one world, across threads and backend processes.
     * Read authoritative state inside work, validate it, then persist. Runtime
     * exceptions roll back the entire unit. Never call AI/network services here.
     */
    @Transactional
    public <T> T inWorld(String worldKey, Function<SharedWorld, T> work) {
        Objects.requireNonNull(work, "work must not be null");
        long start = System.nanoTime();
        var context = LogContext.snapshot();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCompletion(int status) {
                    try (var ignored = LogContext.restore(context)) {
                        String outcome = status == STATUS_COMMITTED ? "COMMITTED" : status == STATUS_ROLLED_BACK ? "ROLLED_BACK" : "UNKNOWN";
                        LOG.atLevel(status == STATUS_COMMITTED ? org.slf4j.event.Level.DEBUG : org.slf4j.event.Level.WARN)
                                .log("transaction.completed outcome={} durationMs={}", outcome, elapsed(start));
                    }
                }
            });
        }
        SharedWorld world = worlds.lockByKey(worldKey)
                .orElseThrow(() -> new NoSuchElementException("Shared world does not exist."));
        LOG.debug("transaction.world_locked waitMs={}", elapsed(start));
        return work.apply(world);
    }

    private static long elapsed(long start) {
        return java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
    }
}
