package at.htl.textadventure.application.session;

/** Deliberately does not reveal whether a credential was missing, unknown, expired or revoked. */
public class InvalidPlayerSessionException extends RuntimeException {
    public InvalidPlayerSessionException() {
        super("A valid player session is required.");
    }
}
