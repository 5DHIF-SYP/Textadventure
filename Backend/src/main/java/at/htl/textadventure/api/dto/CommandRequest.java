package at.htl.textadventure.api.dto;

import at.htl.textadventure.command.CommandText;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CommandRequest(@NotBlank @Size(max = CommandText.MAX_LENGTH) String text) {

    @JsonCreator
    public static CommandRequest fromJson(@JsonProperty("text") JsonNode text) {
        // Reject numbers/booleans instead of allowing Jackson to coerce them to strings.
        if (text != null && !text.isNull() && !text.isTextual()) {
            throw new IllegalArgumentException("Command text must be a string.");
        }
        return new CommandRequest(text == null ? null : text.textValue());
    }
}
