package at.htl.textadventure.application;

import at.htl.textadventure.application.session.PlayerSessionService;
import at.htl.textadventure.persistence.PlayerStateRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.*;
import org.springframework.test.web.servlet.*;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.*;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.concurrent.atomic.*;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Real HTTP provider adapter + production runtime/PostgreSQL. No live school credentials. */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class AiGameplayIntegrationTest {
    @Container static final PostgreSQLContainer<?> POSTGRES=new PostgreSQLContainer<>("postgres:17-alpine");
    private static final AtomicInteger calls=new AtomicInteger();
    private static final AtomicInteger responseStatus=new AtomicInteger(200);
    private static final AtomicReference<String> action=new AtomicReference<>("{\"type\":\"INVENTORY\"}");
    private static final AtomicReference<String> lastRequest=new AtomicReference<>();
    private static final AtomicReference<Runnable> duringRequest=new AtomicReference<>();
    private static final AtomicReference<Throwable> failure=new AtomicReference<>();
    private static final HttpServer PROVIDER=provider();
    private static HttpServer provider() {
        try {
            var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
            server.createContext("/api/chat/completions",exchange -> {
                try {
                    calls.incrementAndGet();
                    lastRequest.set(new String(exchange.getRequestBody().readAllBytes(),StandardCharsets.UTF_8));
                    assertThat(exchange.getRequestHeaders().getFirst("Authorization")).isEqualTo("Bearer fake-school-key");
                    var hook=duringRequest.getAndSet(null); if(hook!=null) hook.run();
                    var json=new ObjectMapper();
                    String body=json.writeValueAsString(java.util.Map.of("choices",java.util.List.of(
                            java.util.Map.of("message",java.util.Map.of("content",action.get())))));
                    var bytes=body.getBytes(StandardCharsets.UTF_8);
                    exchange.getResponseHeaders().set("Content-Type","application/json");
                    exchange.sendResponseHeaders(responseStatus.get(),bytes.length);
                    exchange.getResponseBody().write(bytes);
                } catch(Throwable problem) { failure.set(problem); }
                finally { exchange.close(); }
            });
            server.start(); return server;
        } catch(java.io.IOException e) { throw new ExceptionInInitializerError(e); }
    }
    @DynamicPropertySource static void properties(DynamicPropertyRegistry p) {
        p.add("spring.datasource.url",POSTGRES::getJdbcUrl); p.add("spring.datasource.username",POSTGRES::getUsername);
        p.add("spring.datasource.password",POSTGRES::getPassword);
        p.add("app.world-content.path",() -> Path.of("src/test/resources/legacy-content").toAbsolutePath().normalize().toString());
        p.add("ai.api-key",() -> "fake-school-key"); p.add("ai.model",() -> "test-model");
        p.add("ai.base-url",() -> "http://127.0.0.1:"+PROVIDER.getAddress().getPort()+"/api");
    }
    @AfterAll static void stop() { PROVIDER.stop(0); }
    @Autowired MockMvc mvc;
    @Autowired PlayerSessionService sessions;
    @Autowired GameStartService start;
    @Autowired PlayerStateRepository players;
    @Autowired JdbcTemplate jdbc;
    @Autowired WorldTransactions transactions;
    @Autowired PlatformTransactionManager manager;
    @Autowired ObjectMapper json;
    @Autowired GameCommandService commandService;

    @Test void e01E14ExecutesValidatedAiProposalsAndRejectsFailuresAndStaleContext() throws Exception {
        var session=sessions.create("Private test player"); start.start(session.player());
        String bearer="Bearer "+session.token();
        java.util.function.Function<String,ResultActions> submit=text -> {
            try { return mvc.perform(post("/api/game/commands").header("Authorization",bearer)
                    .contentType("application/json").content(json.writeValueAsString(java.util.Map.of("text",text)))); }
            catch(Exception e) { throw new RuntimeException(e); }
        };
        submit.apply("look").andExpect(status().isOk()); assertThat(calls.get()).isZero();
        submit.apply("Could you inspect my bag, please?").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ok")).andExpect(jsonPath("$.inventory.items").isEmpty());
        assertThat(calls.get()).isEqualTo(1);
        assertThat(lastRequest.get()).doesNotContain(session.token(),session.player().id().toString(),"Private test player","fake-school-key");
        // The published demo now grants chalk per player instead of seeding a shared chalk pickup.
        submit.apply("talk to teacher").andExpect(jsonPath("$.status").value("ok"));
        submit.apply("answer 1 to teacher").andExpect(jsonPath("$.status").value("ok"));
        action.set("{\"type\":\"MOVE\",\"direction\":\"EAST\"}");
        submit.apply("Please head to the right for me").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ok"));
        long version=players.findById(session.player().id()).orElseThrow().version();
        submit.apply("Could I keep walking to the right?").andExpect(status().isOk()).andExpect(jsonPath("$.code").value("MOVE_BLOCKED"));
        assertThat(players.findById(session.player().id()).orElseThrow().version()).isEqualTo(version);
        var user=json.readTree(lastRequest.get()).path("messages").get(1).path("content").textValue();
        assertThat(user).doesNotContain("flashlight","teacher-01","blackboard");
        submit.apply("drop chalk").andExpect(jsonPath("$.status").value("ok"));
        action.set("{\"type\":\"PICK_UP\",\"itemKey\":\"chalk\"}");
        submit.apply("Can you collect that chalk for me?").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ok"));
        version=players.findById(session.player().id()).orElseThrow().version();
        action.set("{\"type\":\"MOVE\",\"direction\":\"UP\"}");
        int previous=calls.get();
        submit.apply("Perform a mysterious action").andExpect(status().isOk()).andExpect(jsonPath("$.code").value("AI_UNAVAILABLE"));
        assertThat(calls.get()).isEqualTo(previous+2);
        responseStatus.set(429);
        submit.apply("Try another unusual action").andExpect(status().isOk()).andExpect(jsonPath("$.code").value("AI_UNAVAILABLE"));
        responseStatus.set(200);
        action.set("{\"type\":\"UNKNOWN\",\"message\":\"Which object do you mean?\"}");
        submit.apply("What about that thing?").andExpect(status().isOk()).andExpect(jsonPath("$.message").value("Which object do you mean?"));
        assertThat(players.findById(session.player().id()).orElseThrow().version()).isEqualTo(version);
        action.set("{\"type\":\"LOOK\"}");
        duringRequest.set(() -> new TransactionTemplate(manager).executeWithoutResult(tx -> {
            jdbc.execute("SET LOCAL lock_timeout='1s'");
            transactions.inWorld("main-world",world -> {
                var player=players.findById(session.player().id()).orElseThrow();
                players.savePosition(player.playerId(),world.worldKey(),"main-hall-0-0",player.version());
                return null;
            });
        }));
        submit.apply("Describe the place around me please").andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONFLICT"));
        assertThat(failure.get()).isNull(); // Provider hook acquired the world lock: AI call held no transaction lock.
        assertThat(players.findById(session.player().id()).orElseThrow().currentTileKey()).isEqualTo("main-hall-0-0");
        assertThat(jdbc.queryForObject("SELECT snapshot->'inventory'->>'chalk' FROM player_game_state WHERE player_id=?",String.class,session.player().id())).isEqualTo("1");
        // A shared-world change must also invalidate the proposal when this player's version is unchanged.
        var bob=sessions.create("Other private player"); start.start(bob.player());
        long savedVersion=players.findById(session.player().id()).orElseThrow().version();
        action.set("{\"type\":\"MOVE\",\"direction\":\"EAST\"}");
        duringRequest.set(() -> org.assertj.core.api.Assertions.assertThat(
                commandService.submit(bob.player(),"take flashlight").outcome())
                .isEqualTo(at.htl.textadventure.application.game.GameCommandResult.Outcome.OK));
        submit.apply("Could you move me a little farther?").andExpect(status().isConflict());
        assertThat(players.findById(session.player().id()).orElseThrow().version()).isEqualTo(savedVersion);
        assertThat(failure.get()).isNull();
    }
}
