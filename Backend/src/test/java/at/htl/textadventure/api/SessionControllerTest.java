package at.htl.textadventure.api;

import at.htl.textadventure.api.session.CurrentPlayerResolver;
import at.htl.textadventure.application.GameCommandService;
import at.htl.textadventure.application.WorldTransactions;
import at.htl.textadventure.application.game.GameViewProjector;
import at.htl.textadventure.persistence.PlayerStateRepository;
import at.htl.textadventure.application.session.PlayerSessionService;
import at.htl.textadventure.application.session.PlayerSessionStore;
import at.htl.textadventure.application.session.SchoolDirectory;
import at.htl.textadventure.application.session.SessionLoginException;
import at.htl.textadventure.application.session.StoredPlayerSession;
import at.htl.textadventure.config.PlayerSessionConfiguration;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({SessionController.class, CommandController.class})
@Import({PlayerSessionConfiguration.class, PlayerSessionService.class, CurrentPlayerResolver.class, GameCommandService.class})
class SessionControllerTest {
    @MockitoBean private PlayerStateRepository players;
    @MockitoBean private WorldTransactions transactions;
    @MockitoBean private GameViewProjector views;
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper json;
    @MockitoBean private PlayerSessionStore store;
    @MockitoBean private SchoolDirectory directory;
    @MockitoBean private Clock clock;
    @MockitoSpyBean private GameCommandService commands;
    private final Instant now = Instant.parse("2026-11-25T12:00:00Z");
    private final Map<String, StoredPlayerSession> rows = new HashMap<>();

    @BeforeEach
    void storageBoundary() {
        when(clock.instant()).thenReturn(now);
        doAnswer(call -> {
            rows.put(call.getArgument(1), new StoredPlayerSession(call.getArgument(0), call.getArgument(3)));
            return null;
        }).when(store).create(any(), anyString(), any(), any());
        when(store.findByTokenHash(anyString())).thenAnswer(call -> Optional.ofNullable(rows.get(call.getArgument(0))));
        doAnswer(call -> rows.remove(call.getArgument(0))).when(store).revoke(anyString());
    }

    private JsonNode create(String name) throws Exception {
        String body = mvc.perform(post("/api/sessions").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("playerName", name))))
                .andExpect(status().isCreated())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().doesNotExist("Set-Cookie"))
                .andExpect(jsonPath("$.token").isString())
                .andExpect(jsonPath("$.player.playerName").value(name.strip()))
                .andExpect(jsonPath("$.expiresAt").value(now.plus(Duration.ofHours(4)).toString()))
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body);
    }

    private void unauthorized(ResultActions result) throws Exception {
        result.andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.message").value("A valid player session is required. Reconnect with your saved session token or create a new player."))
                .andExpect(jsonPath("$.token").doesNotExist())
                .andExpect(jsonPath("$.player").doesNotExist());
    }

    @Test
    void schoolLoginVerifiesCredentialsBeforeOfferingANameAndKeepsCredentialsOutOfResponses() throws Exception {
        var accountKey = "a".repeat(64);
        when(directory.authenticate("student", "example-password")).thenReturn(accountKey);
        when(store.signIn(eq(accountKey), org.mockito.ArgumentMatchers.isNull(), anyString(), any(), any(), eq(false)))
                .thenThrow(new SessionLoginException(SessionLoginException.Reason.PLAYER_NAME_REQUIRED));
        when(store.signIn(eq(accountKey), any(at.htl.textadventure.domain.player.PlayerIdentity.class), anyString(), any(), any(), eq(false)))
                .thenAnswer(call -> call.getArgument(1));
        var credentials = Map.of("username", "student", "password", "example-password");
        mvc.perform(post("/api/sessions/school").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(credentials)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PLAYER_NAME_REQUIRED"))
                .andExpect(jsonPath("$.token").doesNotExist());
        var enrollment = new HashMap<>(credentials);
        enrollment.put("playerName", "Explorer");
        var response = mvc.perform(post("/api/sessions/school").contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(enrollment)))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.player.playerName").value("Explorer")).andExpect(jsonPath("$.token").isString())
                .andReturn().getResponse().getContentAsString();
        assertThat(response).doesNotContain("student", "example-password", accountKey);
    }

    @Test
    void rejectsBlankOrInvalidSchoolCredentialsWithoutCreatingSessions() throws Exception {
        mvc.perform(post("/api/sessions/school").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"student\",\"password\":\"\"}"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        verifyNoInteractions(directory);
        when(directory.authenticate("student", "incorrect"))
                .thenThrow(new SessionLoginException(SessionLoginException.Reason.INVALID_CREDENTIALS));
        mvc.perform(post("/api/sessions/school").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"student\",\"password\":\"incorrect\"}"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.token").doesNotExist());
        verifyNoInteractions(store);
    }

    @Test
    @DisplayName("E10-05 / E10-07: token authenticates the same identity on reconnect, with no secret in metadata")
    void creationAndReconnect() throws Exception {
        var created = create("  Explorer  ");
        String token = created.get("token").asText();
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(get("/api/sessions/current").header("Authorization", "bEaReR " + token))
                    .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                    .andExpect(jsonPath("$.player.id").value(created.at("/player/id").asText()))
                    .andExpect(jsonPath("$.player.playerName").value("Explorer"))
                    .andExpect(jsonPath("$.expiresAt").value(created.get("expiresAt").asText()))
                    .andExpect(jsonPath("$.token").doesNotExist()).andExpect(jsonPath("$.tokenHash").doesNotExist());
        }
        assertThat(rows).hasSize(1);
    }

    @Test
    void streamingAcceptStillReceivesJson401WhenUnauthorized() throws Exception {
        unauthorized(mvc.perform(get("/api/sessions/current").accept(MediaType.TEXT_EVENT_STREAM)));
    }

    @Test
    @DisplayName("NFR-05: only server-resolved identity reaches commands; same-name players remain isolated")
    void commandIdentityCannotBeSelectedByClient() throws Exception {
        var first = create("Explorer");
        var second = create("Explorer");
        assertThat(first.at("/player/id").asText()).isNotEqualTo(second.at("/player/id").asText());
        mvc.perform(post("/api/game/commands").header("Authorization", "Bearer " + first.get("token").asText())
                        .queryParam("playerId", second.at("/player/id").asText()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"  look  \",\"playerId\":\"" + second.at("/player/id").asText() + "\",\"playerName\":\"Explorer\"}"))
                .andExpect(status().isNotImplemented()).andExpect(header().string("Cache-Control", "no-store"));
        verify(commands).submit(eq(new at.htl.textadventure.domain.player.PlayerIdentity(
                UUID.fromString(first.at("/player/id").asText()), "Explorer")), eq("  look  "));
        mvc.perform(post("/api/commands").header("Authorization", "Bearer " + second.get("token").asText())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"look\"}"))
                .andExpect(status().isNotImplemented());
        verify(commands).submit(eq(new at.htl.textadventure.domain.player.PlayerIdentity(
                UUID.fromString(second.at("/player/id").asText()), "Explorer")), eq("look"));
    }

    @Test
    @DisplayName("E10-07 / NFR-05: expired tokens are rejected without replacing or resetting their player")
    void expiredSessionCannotReconnect() throws Exception {
        var created = create("Explorer");
        when(clock.instant()).thenReturn(Instant.parse(created.get("expiresAt").asText()));
        unauthorized(mvc.perform(get("/api/sessions/current").header("Authorization", "Bearer " + created.get("token").asText())));
        unauthorized(mvc.perform(post("/api/commands").header("Authorization", "Bearer " + created.get("token").asText())
                .contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"look\"}")));
        assertThat(rows).hasSize(1);
        verifyNoInteractions(commands);
    }

    @Test
    @DisplayName("NFR-05: revocation invalidates only the presented credential")
    void revocationAndPlayerIsolation() throws Exception {
        var first = create("Explorer");
        var second = create("Explorer");
        mvc.perform(delete("/api/sessions/current").header("Authorization", "Bearer " + first.get("token").asText()))
                .andExpect(status().isNoContent()).andExpect(header().string("Cache-Control", "no-store"));
        unauthorized(mvc.perform(get("/api/sessions/current").header("Authorization", "Bearer " + first.get("token").asText())));
        mvc.perform(get("/api/sessions/current").header("Authorization", "Bearer " + second.get("token").asText()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.player.id").value(second.at("/player/id").asText()));
        unauthorized(mvc.perform(delete("/api/sessions/current").header("Authorization", "Bearer " + first.get("token").asText())));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Basic abc", "Bearer abc", "Bearer ", "Bearer AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA", "Bearer AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA, Bearer abc", "Bearer  AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"})
    @DisplayName("NFR-05: malformed or unknown sessions cannot access identity or command services")
    void rejectsInvalidAuthorization(String authorization) throws Exception {
        unauthorized(mvc.perform(get("/api/sessions/current").header("Authorization", authorization)));
        unauthorized(mvc.perform(post("/api/commands").header("Authorization", authorization)
                .contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"look\"}")));
        verifyNoInteractions(commands);
    }

    @Test
    void rejectsMissingSessionAndNonHeaderCredentials() throws Exception {
        var created = create("Explorer");
        String token = created.get("token").asText();
        unauthorized(mvc.perform(get("/api/sessions/current").param("token", token).cookie(new Cookie("session", token))));
        unauthorized(mvc.perform(get("/api/sessions/current").header("Authorization", "Bearer " + token, "Bearer " + token)));
        unauthorized(mvc.perform(post("/api/game/commands").contentType(MediaType.APPLICATION_JSON)
                .content("{\"text\":\"look\",\"token\":\"" + token + "\",\"playerName\":\"Explorer\"}")));
        verifyNoInteractions(commands);
    }

    @ParameterizedTest
    @MethodSource("invalidBodies")
    @DisplayName("NFR-06 / NFR-07: invalid session JSON/name returns a safe uncached 400 without persistence")
    void rejectsInvalidCreation(String body) throws Exception {
        mvc.perform(post("/api/sessions").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.message").isString()).andExpect(jsonPath("$.token").doesNotExist());
        verifyNoInteractions(store);
    }

    static Stream<String> invalidBodies() {
        return Stream.of("{}", "null", "[]", "42", "", "{", "{\"playerName\":null}", "{\"playerName\":42}",
                "{\"playerName\":true}", "{\"playerName\":[]}", "{\"playerName\":{}}", "{\"playerName\":\"\"}",
                "{\"playerName\":\"   \"}", "{\"playerName\":\"bad\\nname\"}", "{\"playerName\":\"" + "x".repeat(65) + "\"}");
    }

    @Test
    void rejectsNonJsonCreationAndCrossOriginPreflight() throws Exception {
        mvc.perform(post("/api/sessions").contentType(MediaType.TEXT_PLAIN).content("Explorer"))
                .andExpect(status().isUnsupportedMediaType()).andExpect(header().string("Cache-Control", "no-store"));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options("/api/commands")
                        .header("Origin", "https://untrusted.example").header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "authorization,content-type"))
                .andExpect(status().isForbidden()).andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
        verifyNoInteractions(store);
    }
}
