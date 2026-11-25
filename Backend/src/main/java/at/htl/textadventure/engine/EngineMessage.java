package at.htl.textadventure.engine;

import java.util.List;
import java.util.Objects;

/**
 * One line of player-facing text: a key in {@code messages.properties} plus its arguments
 * ({@code {0}}, {@code {1}}, ...). The backend renders it with Spring's {@code MessageSource}
 * and joins several lines with a line break (E13-02).
 */
public record EngineMessage(String key, List<String> args) {

    public EngineMessage {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("message key must not be blank");
        }
        Objects.requireNonNull(args, "args must not be null");
        args = List.copyOf(args);
    }

    public static EngineMessage of(String key, String... args) {
        return new EngineMessage(key, List.of(args));
    }
}
