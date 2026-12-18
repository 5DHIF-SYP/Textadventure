package at.htl.textadventure.api;

import at.htl.textadventure.api.session.CurrentPlayerResolver;
import at.htl.textadventure.application.GameViewService;
import at.htl.textadventure.application.game.GameBoundaryException;
import at.htl.textadventure.application.game.GameView;
import at.htl.textadventure.application.session.InvalidPlayerSessionException;
import at.htl.textadventure.application.session.StoredPlayerSession;
import at.htl.textadventure.domain.Direction;
import at.htl.textadventure.domain.player.PlayerIdentity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(GameViewController.class)
class GameViewControllerTest {
    @Autowired private MockMvc mvc;
    @MockitoBean private GameViewService views;
    @MockitoBean private CurrentPlayerResolver currentPlayer;
    private final PlayerIdentity player = new PlayerIdentity(UUID.randomUUID(), "Explorer");

    @BeforeEach
    void authenticated() {
        when(currentPlayer.resolve(any())).thenReturn(new StoredPlayerSession(player, Instant.MAX));
    }

    @Test
    @DisplayName("NFR-05/E10-03: view uses only resolved identity and maps allowlisted text")
    void mapsOnlyPermittedView() throws Exception {
        when(views.view(player)).thenReturn(new GameView(new GameView.Location("Hall", "Current tile"),
                Map.of(Direction.NORTH, "A corridor")));
        mvc.perform(get("/api/game/view").param("playerId", UUID.randomUUID().toString()))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().json("""
                        {"location":{"name":"Hall","description":"Current tile"},"directions":{"north":"A corridor"}}
                        """, org.springframework.test.json.JsonCompareMode.STRICT));
        verify(views).view(player);
    }

    @Test
    @DisplayName("E13-04: view carries only the player's own tile coordinate for the map marker")
    void mapsOwnPositionForMapMarker() throws Exception {
        when(views.view(player)).thenReturn(new GameView(new GameView.Location("Main Hall", "Start",
                new GameView.Position(25, 21, 0)), Map.of()));
        mvc.perform(get("/api/game/view"))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"location":{"name":"Main Hall","description":"Start","position":{"x":25,"y":21,"z":0}}}
                        """, org.springframework.test.json.JsonCompareMode.STRICT));
    }

    @Test
    @DisplayName("NFR-05: missing session denies view without loading state")
    void rejectsUnauthenticatedView() throws Exception {
        when(currentPlayer.resolve(any())).thenThrow(new InvalidPlayerSessionException());
        mvc.perform(get("/api/game/view"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"));
        verifyNoInteractions(views);
    }

    @ParameterizedTest
    @EnumSource(GameBoundaryException.Reason.class)
    @DisplayName("NFR-06/NFR-10: application failures map to stable statuses and resource messages")
    void mapsApplicationFailures(GameBoundaryException.Reason reason) throws Exception {
        when(views.view(player)).thenThrow(new GameBoundaryException(reason, new IllegalStateException("PRIVATE DATABASE DETAIL")));
        int expected = switch (reason) {
            case INVALID_REQUEST -> 400;
            case UNAVAILABLE -> 501;
            case PLAYER_NOT_READY, CONFLICT -> 409;
            case WORLD_UNAVAILABLE -> 503;
            case INTERNAL_ERROR -> 500;
        };
        mvc.perform(get("/api/game/view")).andExpect(status().is(expected))
                .andExpect(jsonPath("$.code").value(reason.name()))
                .andExpect(jsonPath("$.message").isString())
                .andExpect(jsonPath("$.cause").doesNotExist())
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("PRIVATE DATABASE DETAIL"))));
    }

    @Test
    @DisplayName("read-only milestone: the view endpoint does not accept POST")
    void rejectsPost() throws Exception {
        mvc.perform(post("/api/game/view")).andExpect(status().isMethodNotAllowed());
        verifyNoInteractions(views);
    }
}
