package at.htl.textadventure.application.game;

/** Application failure categories; contains no HTTP types or player-supplied error text. */
public class GameBoundaryException extends RuntimeException {
    public enum Reason {
        INVALID_REQUEST, UNAVAILABLE, PLAYER_NOT_READY, WORLD_UNAVAILABLE, CONFLICT, INTERNAL_ERROR
    }

    private final Reason reason;

    public GameBoundaryException(Reason reason) {
        this(reason, null);
    }

    public GameBoundaryException(Reason reason, Throwable cause) {
        super(reason.name(), cause);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }

    /** Translate only after the proxied transaction boundary has returned/rolled back. */
    public static GameBoundaryException from(RuntimeException failure) {
        if (failure instanceof GameBoundaryException boundary) {
            return boundary;
        }
        if (failure instanceof org.springframework.dao.ConcurrencyFailureException) {
            return new GameBoundaryException(Reason.CONFLICT, failure);
        }
        if (failure instanceof org.springframework.dao.DataAccessException) {
            return new GameBoundaryException(Reason.WORLD_UNAVAILABLE, failure);
        }
        return new GameBoundaryException(Reason.INTERNAL_ERROR, failure);
    }
}
