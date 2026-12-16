package at.htl.textadventure.api;

import at.htl.textadventure.api.session.CurrentPlayerResolver;
import at.htl.textadventure.application.DebugLocationService;
import at.htl.textadventure.application.DebugLocationService.DebugLocation;
import at.htl.textadventure.application.game.GameBoundaryException;
import at.htl.textadventure.application.session.InvalidPlayerSessionException;
import at.htl.textadventure.application.session.StoredPlayerSession;
import at.htl.textadventure.domain.player.PlayerIdentity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(DebugLocationController.class)
class DebugLocationControllerTest {
    @Autowired private MockMvc mvc;
    @MockitoBean private DebugLocationService locations;
    @MockitoBean private CurrentPlayerResolver currentPlayer;
    private final PlayerIdentity player = new PlayerIdentity(UUID.randomUUID(), "Explorer");

    @BeforeEach
    void authenticated() {
        when(currentPlayer.resolve(any())).thenReturn(new StoredPlayerSession(player, Instant.MAX));
    }

    @Test
    @DisplayName("NFR-05/E02-01: debug location returns only the session player's tile and coordinates")
    void returnsOwnPosition() throws Exception {
        when(locations.location(player)).thenReturn(
                new DebugLocation("school", "og14", "OG14", "og14-30-1", 30, 1, 1));
        mvc.perform(get("/api/debug/location").param("playerId", UUID.randomUUID().toString()))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().json("""
                        {"worldKey":"school","roomKey":"og14","roomName":"OG14","tileKey":"og14-30-1","x":30,"y":1,"z":1}
                        """, JsonCompareMode.STRICT));
        verify(locations).location(player);
    }

    @Test
    @DisplayName("debug location omits a missing room name instead of inventing one")
    void omitsMissingRoomName() throws Exception {
        when(locations.location(player)).thenReturn(new DebugLocation("school", "hall", null, "hall-0-0", 0, 0, 0));
        mvc.perform(get("/api/debug/location"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.roomName").doesNotExist())
                .andExpect(jsonPath("$.z").value(0));
    }

    @Test
    @DisplayName("NFR-05: missing session denies debug location without loading state")
    void rejectsUnauthenticated() throws Exception {
        when(currentPlayer.resolve(any())).thenThrow(new InvalidPlayerSessionException());
        mvc.perform(get("/api/debug/location"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"));
        verifyNoInteractions(locations);
    }

    @Test
    @DisplayName("NFR-06: unassociated player maps to 409 without leaking internal detail")
    void mapsPlayerNotReady() throws Exception {
        when(locations.location(player)).thenThrow(new GameBoundaryException(
                GameBoundaryException.Reason.PLAYER_NOT_READY, new IllegalStateException("PRIVATE DETAIL")));
        mvc.perform(get("/api/debug/location"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PLAYER_NOT_READY"))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("PRIVATE DETAIL"))));
    }

    @Test
    @DisplayName("debug location is read-only and rejects POST")
    void rejectsPost() throws Exception {
        mvc.perform(post("/api/debug/location")).andExpect(status().isMethodNotAllowed());
        verifyNoInteractions(locations);
    }
}
