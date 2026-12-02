package at.htl.textadventure.persistence;

/** Room keys are scoped to their world; room coordinates are represented by its tiles. */
public record RoomDefinition(String worldKey, String roomKey, String name, String description) {
}
