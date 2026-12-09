package at.htl.textadventure.api;

import at.htl.textadventure.api.session.CurrentPlayerResolver;
import at.htl.textadventure.application.*;
import at.htl.textadventure.application.game.*;
import at.htl.textadventure.application.session.*;
import at.htl.textadventure.ai.InterpretationContext;
import at.htl.textadventure.ai.InterpretationResult;
import at.htl.textadventure.command.GameCommand;
import at.htl.textadventure.domain.*;
import at.htl.textadventure.domain.player.PlayerIdentity;
import at.htl.textadventure.engine.*;
import at.htl.textadventure.logging.LogContext;
import at.htl.textadventure.persistence.PlayerStateRepository;
import at.htl.textadventure.persistence.SharedWorld;
import at.htl.textadventure.worlddefinition.GameContent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.*;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** NFR-12/NFR-07: verify the actual console appender and real command boundary together. */
@WebMvcTest(CommandController.class)
@Import(GameCommandService.class)
@ExtendWith(OutputCaptureExtension.class)
class ConsoleLoggingTest {
    @Autowired MockMvc mvc;
    @MockitoBean CurrentPlayerResolver resolver;
    @MockitoBean PlayerStateRepository players;
    @MockitoBean WorldTransactions transactions;
    @MockitoBean GameViewProjector views;
    @MockitoBean GameRuntime runtime;
    @MockitoBean AiCommandFallback ai;
    private final PlayerIdentity player = new PlayerIdentity(UUID.randomUUID(), "PRIVATE_PLAYER_NAME");
    private InterpretationContext context;

    @BeforeEach void fixture() {
        var saved = new at.htl.textadventure.persistence.PlayerState(player.id(), "world", player.playerName(), "start", 0);
        var content = GameContent.builder(new WorldMap(List.of(new Tile("start", "PRIVATE_TILE_DESCRIPTION", true, false)), List.of()), "start").build();
        var state = new GameState(PlayerState.startingAt("start"), new WorldState(Map.of(), Map.of(), Set.of()));
        context = InterpretationContext.from(state, content);
        when(resolver.resolve(any())).thenReturn(new StoredPlayerSession(player, Instant.MAX));
        when(players.findById(player.id())).thenReturn(Optional.of(saved));
        when(transactions.inWorld(eq("world"), any())).thenAnswer(invocation -> {
            Function<SharedWorld, ?> work = invocation.getArgument(1);
            return work.apply(new SharedWorld("world"));
        });
        when(runtime.load(saved)).thenReturn(state);
        when(runtime.engineFor("world")).thenReturn(new DefaultGameEngine(content));
        when(runtime.interpretationContext(saved, state)).thenReturn(Optional.of(context));
        var view = new GameView(new GameView.Location("Hall", "PRIVATE_VIEW_DESCRIPTION"), Map.of());
        when(views.fromEngine(eq("world"), eq("start"), any())).thenReturn(view);
        when(runtime.enrich(any(), eq(saved), eq(state))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test void logsAcceptedCommandWithConsoleTimestampAndCorrelation(CapturedOutput output) throws Exception {
        var result = mvc.perform(post("/api/commands").contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"look\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ok")).andReturn();
        String requestId = result.getResponse().getHeader("X-Request-ID");
        assertThat(UUID.fromString(requestId)).isNotNull();
        assertThat(output.getOut()).contains("request=" + requestId, "player=" + player.id(), "command.started input=\"look\"",
                "command.parsed source=parser action=Look", "command.completed outcome=OK code=NONE durationMs=", "http.completed")
                .containsPattern("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}\\.\\d{3}")
                .doesNotContain("PRIVATE_PLAYER_NAME", "PRIVATE_TILE_DESCRIPTION", "PRIVATE_VIEW_DESCRIPTION");
        assertThat(LogContext.snapshot()).isEmpty();
    }

    @Test void distinguishesGameplayRejectionFromHttpFailure(CapturedOutput output) throws Exception {
        mvc.perform(post("/api/commands").contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"go north\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("rejected"));
        assertThat(output.getOut()).contains("action=Move", "command.completed outcome=REJECTED", "status=200");
        verify(runtime, never()).save(any(), any(), any());
    }

    @Test void logsAiSourceAndFinalEngineOutcome(CapturedOutput output) throws Exception {
        when(ai.interpret(eq(player), anyString(), eq(runtime))).thenReturn(Optional.of(new AiCommandFallback.Proposal(
                new AiContextService.Snapshot("world", 0, context), new InterpretationResult.Recognized(new GameCommand.Look()))));
        mvc.perform(post("/api/commands").contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"describe my surroundings please\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ok"));
        assertThat(output.getOut()).contains("command.parsed source=ai action=Look", "command.completed outcome=OK");
    }

    @Test void logsValidationAndAuthenticationFailuresWithoutBodiesOrTokens(CapturedOutput output) throws Exception {
        mvc.perform(post("/api/commands").contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"PRIVATE_INVALID_BODY\",\"text\":42}"))
                .andExpect(status().isBadRequest());
        when(resolver.resolve(any())).thenThrow(new InvalidPlayerSessionException());
        mvc.perform(post("/api/commands").header("Authorization", "Bearer PRIVATE_HEADER_TOKEN")
                        .queryParam("token", "PRIVATE_QUERY_TOKEN").contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"look\"}"))
                .andExpect(status().isUnauthorized());
        assertThat(output.getOut()).contains("status=400", "status=401", "session.rejected code=UNAUTHORIZED")
                .doesNotContain("PRIVATE_INVALID_BODY", "PRIVATE_HEADER_TOKEN", "PRIVATE_QUERY_TOKEN");
        verifyNoInteractions(runtime);
    }

    @Test void tracesDatabaseFailureButDoesNotPrintSqlOrSecrets(CapturedOutput output) throws Exception {
        when(players.findById(player.id())).thenThrow(new DataAccessResourceFailureException("PRIVATE_SQL password=PRIVATE_PASSWORD"));
        mvc.perform(post("/api/commands").contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"look\"}"))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("WORLD_UNAVAILABLE"));
        assertThat(output.getOut()).contains("command.failed code=WORLD_UNAVAILABLE", "DataAccessResourceFailureException",
                "GameCommandService.java", "status=503").doesNotContain("PRIVATE_SQL", "PRIVATE_PASSWORD");
        assertThat(LogContext.snapshot()).isEmpty();
    }

    @Test void redactsPlayerSuppliedCredentialsInEveryConsoleLine(CapturedOutput output) throws Exception {
        mvc.perform(post("/api/commands").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"try password=PRIVATE_INPUT_SECRET Bearer PRIVATE_BEARER_SECRET\\nFORGED\"}"))
                .andExpect(status().isOk());
        assertThat(output.getOut()).contains("[REDACTED]", "\\nFORGED")
                .doesNotContain("PRIVATE_INPUT_SECRET", "PRIVATE_BEARER_SECRET", "\nFORGED");
    }
}
