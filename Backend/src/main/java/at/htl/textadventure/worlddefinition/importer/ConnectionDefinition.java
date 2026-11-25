package at.htl.textadventure.worlddefinition.importer;

import at.htl.textadventure.domain.Direction;

/** An authored directed edge; reverse exits are never synthesized. */
public record ConnectionDefinition(String fromTileKey, Direction direction, String toTileKey) {
}
