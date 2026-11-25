package at.htl.textadventure.worlddefinition.importer;

/** Startup/import diagnostics for authors; never an HTTP response containing hidden content. */
public class ContentValidationException extends IllegalArgumentException {
    public ContentValidationException(String message) {
        super(message);
    }

    public ContentValidationException(String message, Throwable cause) {
        super(message, cause);
    }
}
