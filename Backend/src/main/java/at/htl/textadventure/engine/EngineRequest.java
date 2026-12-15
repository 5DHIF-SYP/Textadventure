package at.htl.textadventure.engine;

import at.htl.textadventure.command.GameCommand;

import java.util.Objects;

/**
 * Input for one engine call: the loaded state and an already parsed, typed command.
 *
 * <p>The engine never receives raw player text. Text is turned into a {@link GameCommand}
 * by the {@code CommandParser} (and later by the AI interpreter, E01/E14-01) before it
 * reaches the engine.
 */
public record EngineRequest(GameState gameState, GameCommand command,
        java.util.Map<String,at.htl.textadventure.domain.QuestProgressRules.Progress> quests) {
    public EngineRequest(GameState state, GameCommand command) { this(state, command, java.util.Map.of()); }

    public EngineRequest {
        Objects.requireNonNull(gameState, "gameState must not be null");
        Objects.requireNonNull(command, "command must not be null");
        quests = java.util.Map.copyOf(quests);
    }
}
