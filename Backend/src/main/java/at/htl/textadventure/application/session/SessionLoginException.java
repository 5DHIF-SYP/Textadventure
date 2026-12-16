package at.htl.textadventure.application.session;

public class SessionLoginException extends RuntimeException {
    public enum Reason {
        INVALID_CREDENTIALS, SCHOOL_LOGIN_UNAVAILABLE, PLAYER_NAME_REQUIRED, PLAYER_NAME_TAKEN, TOO_MANY_LOGIN_ATTEMPTS
    }

    private final Reason reason;

    public SessionLoginException(Reason reason) {
        super(reason.name());
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
