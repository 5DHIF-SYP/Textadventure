package at.htl.textadventure.application.session;

public class InvalidPlayerNameException extends RuntimeException {
    public InvalidPlayerNameException() {
        super("Invalid player name.");
    }
}
