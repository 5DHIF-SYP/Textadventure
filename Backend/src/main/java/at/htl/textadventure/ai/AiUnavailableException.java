package at.htl.textadventure.ai;

/**
 * The AI did not answer in time or failed (E01-06, NFR-13). The message must not contain API
 * keys or other secrets, because it may be logged.
 */
public class AiUnavailableException extends Exception {

    public AiUnavailableException(String message) {
        super(message);
    }

    public AiUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
