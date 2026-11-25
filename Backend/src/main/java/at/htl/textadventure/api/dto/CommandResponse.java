package at.htl.textadventure.api.dto;

public sealed interface CommandResponse permits CommandResponse.Rejected {
    record Rejected(String code, String message) implements CommandResponse {
        public String getStatus() {
            return "rejected";
        }
    }
}
