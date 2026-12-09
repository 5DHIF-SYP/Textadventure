package at.htl.textadventure.realtime;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Trusted backend audience; contains no gameplay payload. Never accepted from an HTTP request. */
public record CommittedNotification(UUID notificationId, Set<UUID> affectedPlayerIds) {
    public CommittedNotification {
        Objects.requireNonNull(notificationId);
        affectedPlayerIds = Set.copyOf(affectedPlayerIds);
        if (affectedPlayerIds.isEmpty()) { throw new IllegalArgumentException("A notification needs affected players."); }
    }
}
