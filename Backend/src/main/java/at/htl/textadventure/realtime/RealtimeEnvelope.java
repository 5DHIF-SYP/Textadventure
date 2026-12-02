package at.htl.textadventure.realtime;

import java.time.Instant;
import java.util.UUID;

/** Metadata-only invalidation. Sequence is delivery order within this stream, not a game-state revision. */
public record RealtimeEnvelope(int protocolVersion, UUID streamId, long sequence, String type,
                               UUID notificationId, Instant emittedAt) {
}
