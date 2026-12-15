package at.htl.textadventure.api.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;

public record SchoolLoginRequest(String username, String password, String playerName) {
    @JsonCreator
    public static SchoolLoginRequest fromJson(@JsonProperty("username") JsonNode username,
                                              @JsonProperty("password") JsonNode password,
                                              @JsonProperty("playerName") JsonNode playerName) {
        return new SchoolLoginRequest(text(username), text(password), text(playerName));
    }

    private static String text(JsonNode value) {
        if (value == null || value.isNull()) return null;
        if (!value.isTextual()) throw new IllegalArgumentException("Sign-in fields must be strings.");
        return value.textValue();
    }

    @Override
    public String toString() {
        return "SchoolLoginRequest[redacted]";
    }
}
