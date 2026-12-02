package at.htl.textadventure.api.dto;

import at.htl.textadventure.application.game.GameCommandResult;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.Locale;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record CommandResponse(String status, String code, String message, GameViewResponse view) {
    public static CommandResponse from(GameCommandResult result) {
        return new CommandResponse(result.outcome().name().toLowerCase(Locale.ROOT),
                result.code() == null ? null : result.code().name(), result.message(),
                result.view() == null ? null : GameViewResponse.from(result.view()));
    }

    public static CommandResponse error(String code, String message) {
        return new CommandResponse("error", code, message, null);
    }
}
