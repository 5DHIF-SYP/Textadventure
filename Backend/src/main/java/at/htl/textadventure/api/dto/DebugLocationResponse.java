package at.htl.textadventure.api.dto;

import at.htl.textadventure.application.DebugLocationService.DebugLocation;
import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record DebugLocationResponse(String worldKey, String roomKey, String roomName, String tileKey,
                                    int x, int y, int z) {
    public static DebugLocationResponse from(DebugLocation location) {
        return new DebugLocationResponse(location.worldKey(), location.roomKey(), location.roomName(),
                location.tileKey(), location.x(), location.y(), location.z());
    }
}
