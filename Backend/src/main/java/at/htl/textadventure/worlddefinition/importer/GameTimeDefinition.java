package at.htl.textadventure.worlddefinition.importer;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Authored metadata only. This is neither a running clock nor a runtime time anchor. */
public record GameTimeDefinition(LocalDateTime startDateTime, BigDecimal realSecondsPerGameDay, long scaleVersion) {
}
