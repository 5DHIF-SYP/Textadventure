package at.htl.textadventure.application;

import at.htl.textadventure.engine.RejectionCode;

/** The outcome presented after attempting a command for an authenticated player. */
public sealed interface GameCommandOutcome permits GameCommandOutcome.Accepted, GameCommandOutcome.Rejected,
        GameCommandOutcome.Unavailable {
    record Accepted(String message, GameView view, CommandDetails details) implements GameCommandOutcome {
        public Accepted(String message, GameView view) {
            this(message, view, null);
        }
    }

    record Rejected(RejectionCode code, String message) implements GameCommandOutcome {
    }

    record Unavailable(String message) implements GameCommandOutcome {
    }
}
