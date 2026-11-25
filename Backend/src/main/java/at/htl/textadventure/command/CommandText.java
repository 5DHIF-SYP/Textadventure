package at.htl.textadventure.command;

/** Shared API/parser boundary, measured on the original text in UTF-16 code units. */
public final class CommandText {
    public static final int MAX_LENGTH = 1000;

    private CommandText() {
    }

    public static boolean isValid(String text) {
        return text != null && !text.isBlank() && text.length() <= MAX_LENGTH;
    }
}
