package at.htl.textadventure.application.game;

import at.htl.textadventure.engine.RejectionCode;

public record GameCommandResult(Outcome outcome, String message, RejectionCode code, GameView view) {
    public enum Outcome { OK, REJECTED }
}
