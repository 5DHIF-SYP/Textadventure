package at.htl.textadventure.logging;

import org.slf4j.MDC;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Scoped diagnostic IDs; always restore a reused thread's previous context. */
public final class LogContext implements AutoCloseable {
    private final Map<String, String> previous = MDC.getCopyOfContextMap();

    private LogContext(Map<String, String> values) {
        MDC.clear();
        MDC.setContextMap(values);
    }

    public static LogContext restore(Map<String, String> values) {
        return new LogContext(values);
    }

    public static Map<String, String> snapshot() {
        var context = MDC.getCopyOfContextMap();
        return context == null ? Map.of() : Map.copyOf(context);
    }

    public static LogContext command(UUID playerId) {
        var values = new HashMap<>(snapshot());
        values.put("commandId", UUID.randomUUID().toString());
        values.put("playerId", playerId.toString());
        return restore(values);
    }

    @Override public void close() {
        MDC.clear();
        if (previous != null) MDC.setContextMap(previous);
    }
}
