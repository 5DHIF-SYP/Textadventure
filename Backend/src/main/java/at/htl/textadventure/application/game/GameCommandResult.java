package at.htl.textadventure.application.game;

import at.htl.textadventure.engine.RejectionCode;
import at.htl.textadventure.engine.InventoryView;
import at.htl.textadventure.application.CommandDetails;

public record GameCommandResult(Outcome outcome, String message, RejectionCode code, GameView view,
                                CommandDetails details, InventoryView inventory) {
    public GameCommandResult(Outcome outcome, String message, RejectionCode code, GameView view) {
        this(outcome, message, code, view, null, null);
    }
    public enum Outcome { OK, REJECTED }
}
