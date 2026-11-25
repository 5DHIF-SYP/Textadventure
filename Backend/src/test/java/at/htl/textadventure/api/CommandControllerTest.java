package at.htl.textadventure.api;

import at.htl.textadventure.application.GameCommandService;
import at.htl.textadventure.api.session.CurrentPlayerResolver;
import at.htl.textadventure.application.session.StoredPlayerSession;
import at.htl.textadventure.domain.player.PlayerIdentity;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Map;
import java.util.UUID;
import java.time.Instant;
import java.util.stream.Stream;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CommandController.class)
@Import(GameCommandService.class)
class CommandControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoSpyBean
    private GameCommandService gameCommandService;

    @MockitoBean
    private CurrentPlayerResolver currentPlayer;

    private final PlayerIdentity player = new PlayerIdentity(UUID.randomUUID(), "Explorer");

    @BeforeEach
    void authenticatedPlayer() {
        when(currentPlayer.resolve(any())).thenReturn(new StoredPlayerSession(player, Instant.MAX));
    }

    @ParameterizedTest
    @MethodSource("validCommands")
    @DisplayName("E01-01 (partial) / E13-09: forwards raw text to the application boundary")
    void forwardsTextUnchangedAndReportsMissingEngine(String text) throws Exception {
        mockMvc.perform(post("/api/game/commands")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("text", text))))
                .andExpect(status().isNotImplemented())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value("rejected"))
                .andExpect(jsonPath("$.code").value("COMMANDS_UNAVAILABLE"))
                .andExpect(jsonPath("$.message").value(
                        "Commands cannot be executed yet. The game engine is not connected."));

        verify(gameCommandService).submit(player, text);
    }

    static Stream<String> validCommands() {
        return Stream.of("look", "  Go north!  ", "look at the caf\u00e9 \uD83D\uDDDD", "x".repeat(1000));
    }

    @Test
    void legacyRouteRemainsAvailable() throws Exception {
        mockMvc.perform(post("/api/commands")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"look\"}"))
                .andExpect(status().isNotImplemented())
                .andExpect(jsonPath("$.code").value("COMMANDS_UNAVAILABLE"))
                .andExpect(jsonPath("$.message").isString());

        verify(gameCommandService).submit(player, "look");
    }

    @ParameterizedTest
    @MethodSource("invalidRequests")
    @DisplayName("NFR-06 / NFR-10: invalid JSON or text never reaches the application boundary")
    void rejectsInvalidRequests(String body) throws Exception {
        mockMvc.perform(post("/api/game/commands")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value("rejected"))
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(jsonPath("$.message").value(
                        "Please send a command as JSON with a non-blank 'text' string of at most 1000 characters."));

        verifyNoInteractions(gameCommandService);
    }

    static Stream<String> invalidRequests() {
        return Stream.of(
                "{}", "{\"text\":null}", "{\"text\":\"\"}", "{\"text\":\" \\t\\n\"}",
                "{\"text\":\"" + "x".repeat(1001) + "\"}",
                "{\"text\":42}", "{\"text\":1.5}", "{\"text\":true}",
                "{\"text\":[]}", "{\"text\":{}}", "{\"text\":", "[]", "42", "null", "");
    }

    @ParameterizedTest
    @ValueSource(strings = {"text/plain", "application/xml"})
    @DisplayName("NFR-06: command submission requires a JSON request")
    void rejectsUnsupportedContentTypes(String contentType) throws Exception {
        mockMvc.perform(post("/api/game/commands").contentType(contentType).content("look"))
                .andExpect(status().isUnsupportedMediaType());

        verifyNoInteractions(gameCommandService);
    }
}
