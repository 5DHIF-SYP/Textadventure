package at.htl.textadventure.api.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;

public record CreateSessionRequest(String playerName) {
    @JsonCreator
    public static CreateSessionRequest fromJson(@JsonProperty("playerName") JsonNode playerName) {
        if (playerName != null && !playerName.isNull() && !playerName.isTextual()) {
            throw new IllegalArgumentException("Player name must be a string.");
        }
        return new CreateSessionRequest(playerName == null ? null : playerName.textValue());
    }
}
