package at.htl.textadventure.api.dto;

import at.htl.textadventure.application.CommandDetails;
import at.htl.textadventure.application.GameView;
import at.htl.textadventure.engine.InventoryView;
import com.fasterxml.jackson.annotation.JsonInclude;

public sealed interface CommandResponse permits CommandResponse.Accepted, CommandResponse.Rejected {
    record Accepted(String message, GameView view,
                    @JsonInclude(JsonInclude.Include.NON_NULL) CommandDetails result,
                    @JsonInclude(JsonInclude.Include.NON_NULL) InventoryView inventory) implements CommandResponse {
        public String getStatus() {
            return "ok";
        }
    }

    record Rejected(String code, String message) implements CommandResponse {
        public String getStatus() {
            return "rejected";
        }
    }
}
