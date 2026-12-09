package at.htl.textadventure.logging;

import java.util.IdentityHashMap;
import java.util.regex.Pattern;

/** Bounded console diagnostics, without credentials, payload dumps or forged log lines. */
public final class SafeLog {
    private static final int MAX_INPUT = 1000;
    private static final Pattern BEARER = Pattern.compile("(?i)\\b(Bearer|Basic)\\s+[^\\s\"',;]+");
    private static final Pattern SECRET = Pattern.compile(
            "(?i)((?:[\\w.-]*(?:password|passwd|secret|token|api[-_]?key|authorization))\\b[\\\"']?\\s*[:=]\\s*)"
                    + "(?:\"[^\"]*\"|'[^']*'|[^\\s,;&}]+)");
    // Includes unlabelled session tokens, hashes and common provider keys.
    private static final Pattern OPAQUE = Pattern.compile("[A-Za-z0-9_+/=-]{40,}|\\bsk-[A-Za-z0-9_-]+");

    private SafeLog() { }

    public static String input(String text) {
        if (text == null) return "";
        // Redact before truncation, so a cut-off label cannot expose part of its value.
        String safe = BEARER.matcher(text).replaceAll("$1 [REDACTED]");
        safe = SECRET.matcher(safe).replaceAll("$1[REDACTED]");
        safe = OPAQUE.matcher(safe).replaceAll("[REDACTED]");
        var result = new StringBuilder();
        for (int offset = 0; offset < safe.length(); ) {
            int point = safe.codePointAt(offset);
            offset += Character.charCount(point);
            String escaped = switch (point) {
                case '\n' -> "\\n";
                case '\r' -> "\\r";
                case '\t' -> "\\t";
                case '"' -> "\\\"";
                case '\\' -> "\\\\";
                default -> Character.isISOControl(point) || Character.getType(point) == Character.FORMAT
                        || point == 0x2028 || point == 0x2029 ? "?" : new String(Character.toChars(point));
            };
            if (result.length() + escaped.length() > MAX_INPUT) return result + "...";
            result.append(escaped);
        }
        return result.toString();
    }

    /** Keep types, source lines and causes. Exception messages may contain SQL, keys or bodies. */
    public static Throwable exception(Throwable failure) {
        return copy(failure, new IdentityHashMap<>(), 0);
    }

    private static Throwable copy(Throwable failure, IdentityHashMap<Throwable, Boolean> seen, int depth) {
        if (failure == null || depth >= 8 || seen.put(failure, true) != null) return null;
        var safe = new DiagnosticException(failure.getClass().getName());
        var frames = failure.getStackTrace();
        safe.setStackTrace(java.util.Arrays.copyOf(frames, Math.min(frames.length, 64)));
        var cause = copy(failure.getCause(), seen, depth + 1);
        if (cause != null) safe.initCause(cause);
        var suppressed = failure.getSuppressed();
        for (int i = 0; i < Math.min(suppressed.length, 4); i++) {
            var item = copy(suppressed[i], seen, depth + 1);
            if (item != null) safe.addSuppressed(item);
        }
        return safe;
    }

    private static final class DiagnosticException extends RuntimeException {
        private final String type;
        private DiagnosticException(String type) { super(type + " (message omitted)"); this.type = type; }
        @Override public String toString() { return type + " (message omitted)"; }
    }
}
