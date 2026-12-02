package at.htl.textadventure.engine;

import java.util.List;
import java.util.Objects;

/**
 * Outcome of one engine call. Maps directly to the frontend's
 * {@code status: "ok"} and {@code status: "rejected"} responses.
 */
public sealed interface EngineResult permits EngineResult.Accepted, EngineResult.Rejected {

    /** Player-facing text, one entry per line. */
    List<EngineMessage> messages();

    /**
     * The command was valid. The backend saves what changed in {@code updatedState} before responding.
     * For read-only commands such as {@code look}, {@code updatedState} equals the input state.
     */
    record Accepted(GameState updatedState, List<EngineMessage> messages) implements EngineResult {

        public Accepted {
            Objects.requireNonNull(updatedState, "updatedState must not be null");
            Objects.requireNonNull(messages, "messages must not be null");
            messages = List.copyOf(messages);
            if (messages.isEmpty()) {
                throw new IllegalArgumentException("an accepted command needs at least one message");
            }
        }
    }

    /** The command was not allowed. Nothing may be saved (E02-04, E04-06). */
    record Rejected(RejectionCode code, List<String> args) implements EngineResult {

        public Rejected {
            Objects.requireNonNull(code, "code must not be null");
            Objects.requireNonNull(args, "args must not be null");
            args = List.copyOf(args);
            if (args.size() != code.argumentCount()) {
                throw new IllegalArgumentException(code + " needs " + code.argumentCount() + " argument(s)");
            }
        }

        public Rejected(RejectionCode code, String... args) {
            this(code, List.of(args));
        }

        @Override
        public List<EngineMessage> messages() {
            return List.of(new EngineMessage(code.messageKey(), args));
        }
    }
}
