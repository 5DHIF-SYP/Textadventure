package at.htl.textadventure.engine;

/**
 * Why a command was not executed. The name is sent to the frontend as {@code code}
 * in {@code { "status": "rejected", "code": ..., "message": ... }}.
 */
public enum RejectionCode {

    /** The text could not be turned into a known command. Set by the backend when the parser finds nothing. */
    INSUFFICIENT_FUNDS("engine.rejected.insufficient-funds",0),
    QUEST_NOT_READY("engine.rejected.quest-not-ready",0),
    UNKNOWN_COMMAND("engine.rejected.unknown-command", 0),

    /** No connection in that direction, or the destination is not walkable or blocked (E02-04). */
    MOVE_BLOCKED("engine.rejected.move-blocked", 0),

    /** An explicit non-player collision obstacle occupies the destination (E02-04). */
    TILE_OCCUPIED("engine.rejected.tile-occupied", 0),

    /** The way is locked and the player does not carry the right item (E03-03, E03-04, E03-07). */
    LOCKED("engine.rejected.locked", 0),

    /** Nothing with that name is visible here (E04-06). */
    NOT_HERE("engine.rejected.not-here", 0),

    /** The player does not carry an item with that name. */
    NOT_CARRIED("engine.rejected.not-carried", 0),

    /** The words match more than one thing; the message lists them (E01-07). */
    AMBIGUOUS("engine.rejected.ambiguous", 1),

    /** Objects and NPCs cannot be picked up (E04-06). */
    CANNOT_TAKE("engine.rejected.cannot-take", 1),

    /** Picking up the item would go over the weight limit (E05-04). */
    TOO_HEAVY("engine.rejected.too-heavy", 1),

    /** The player already carries the maximum amount of this item. */
    STACK_FULL("engine.rejected.stack-full", 1),

    /** There is no rule for this combination (E05-07). */
    NO_EFFECT("engine.rejected.no-effect", 0),

    /** The stored position or the world data is inconsistent. */
    WORLD_ERROR("engine.rejected.world-error", 0),

    /**
     * The parser did not understand the text and a configured AI failed, timed out or answered in
     * an invalid format, even after a retry. Without a configured AI it is {@link #UNKNOWN_COMMAND}.
     * Nothing is changed (E01-06, NFR-13).
     */
    AI_UNAVAILABLE("engine.rejected.ai-unavailable", 0);

    private final String messageKey;
    private final int argumentCount;

    RejectionCode(String messageKey, int argumentCount) {
        this.messageKey = messageKey;
        this.argumentCount = argumentCount;
    }

    /** Key of the player-facing text in {@code messages.properties}. */
    public String messageKey() {
        return messageKey;
    }

    /** Number of {@code {n}} placeholders in the text. */
    public int argumentCount() {
        return argumentCount;
    }
}
