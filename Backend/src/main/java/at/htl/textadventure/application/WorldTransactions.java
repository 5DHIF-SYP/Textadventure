package at.htl.textadventure.application;

import at.htl.textadventure.persistence.SharedWorld;
import at.htl.textadventure.persistence.SharedWorldRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.function.Function;

/** Transaction boundary for future engine calls; performs no parsing or game rules. */
@Service
public class WorldTransactions {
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
        SharedWorld world = worlds.lockByKey(worldKey)
                .orElseThrow(() -> new NoSuchElementException("Shared world does not exist."));
        return work.apply(world);
    }
}
