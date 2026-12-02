package at.htl.textadventure.ai;

import at.htl.textadventure.command.GameCommand;

import java.util.Objects;
import java.util.Optional;

/** Outcome of interpreting one player text. Only {@link Recognized} leads to an engine call. */
public sealed interface InterpretationResult {

    /** A command proposal. The engine checks it like any typed command (E14-01). */
    record Recognized(GameCommand command) implements InterpretationResult {

        public Recognized {
            Objects.requireNonNull(command, "command must not be null");
        }
    }

    /**
     * The intent is unclear, unsupported or refers to something the player cannot see or carry,
     * or no AI is configured (E01-05). {@code question} is the AI's short clarification question for {@code UNKNOWN}
     * (E01-07), at most {@link AiActionMapper#MAX_QUESTION_LENGTH} characters.
     */
    record Unclear(Optional<String> question) implements InterpretationResult {

        public Unclear {
            Objects.requireNonNull(question, "question must not be null (use Optional.empty())");
        }

        public static Unclear withoutQuestion() {
            return new Unclear(Optional.empty());
        }
    }

    /** A configured AI timed out, failed or answered in an invalid format (E01-06, NFR-13). */
    record Unavailable() implements InterpretationResult {
    }
}
