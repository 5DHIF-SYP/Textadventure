package at.htl.textadventure.persistence;

/** Runtime world identity and transaction-lock target; future runtime fields belong here. */
public record SharedWorld(String worldKey) {
}
