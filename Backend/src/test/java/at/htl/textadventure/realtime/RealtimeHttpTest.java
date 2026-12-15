package at.htl.textadventure.realtime;

import at.htl.textadventure.api.RealtimeController;
import at.htl.textadventure.api.SessionController;
import at.htl.textadventure.api.GameViewController;
import at.htl.textadventure.api.GameBoundaryExceptionHandler;
import at.htl.textadventure.application.GameViewService;
import at.htl.textadventure.application.game.GameView;
import at.htl.textadventure.application.game.GameBoundaryException;
import at.htl.textadventure.api.session.*;
import at.htl.textadventure.application.session.*;
import at.htl.textadventure.config.PlayerSessionConfiguration;
import at.htl.textadventure.config.RealtimeConfiguration;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.*;
import java.io.*;
import java.net.URI;
import java.net.http.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.any;

/** Real HTTP/SSE sockets with test-only session storage; PostgreSQL tests remain separate. */
@SpringBootTest(classes = RealtimeHttpTest.Fixture.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"logging.level.root=WARN", "logging.level.org.springframework.web=WARN", "debug=false", "management.endpoint.health.group.readiness.include=readinessState",
                "app.realtime.heartbeat-interval=1s", "app.realtime.max-connection-age=30s", "app.realtime.max-connections-per-player=2"})
class RealtimeHttpTest {
    @LocalServerPort int port;
    @Autowired ObjectMapper json;
    @Autowired PlayerSessionService sessions;
    @Autowired RealtimeHub hub;
    @Autowired GameViewService views;

    @EnableAutoConfiguration(exclude = {DataSourceAutoConfiguration.class, FlywayAutoConfiguration.class})
    @Import({RealtimeController.class, SessionController.class, GameViewController.class, GameBoundaryExceptionHandler.class,
            CurrentPlayerResolver.class, SessionExceptionHandler.class,
            SessionResponseProtection.class, PlayerSessionService.class, PlayerSessionConfiguration.class, RealtimeConfiguration.class,
            at.htl.textadventure.application.PlayerPresence.class})
    static class Fixture {
        @Bean PlayerSessionStore sessionStore() { return new RealtimeHubTest.MemoryStore(); }
        @Bean GameViewService views() { return mock(GameViewService.class); }
    }

    private HttpRequest.Builder request(String path, String token) {
        var builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).timeout(Duration.ofSeconds(5))
                .header("Accept", "text/event-stream");
        if (token != null) builder.header("Authorization", "Bearer " + token);
        return builder;
    }

    @Test void authenticatesIsolatesStreamsAndResynchronizesAfterReconnectOverRealHttp() throws Exception {
        try (var http = HttpClient.newHttpClient()) {
            for (String token : Arrays.asList(null, "invalid", "A".repeat(43))) {
                var response = http.send(request("/api/realtime", token).GET().build(), HttpResponse.BodyHandlers.ofString());
                assertThat(response.statusCode()).isEqualTo(401);
                assertThat(response.headers().firstValue("WWW-Authenticate")).contains("Bearer");
                assertThat(response.headers().firstValue("Content-Type").orElseThrow()).startsWith("application/json");
            }
            var alice = sessions.create("Same name"); var bob = sessions.create("Same name");
            when(views.view(any())).thenThrow(new GameBoundaryException(GameBoundaryException.Reason.PLAYER_NOT_READY));
            var unassociated = http.send(request("/api/game/view", alice.token()).setHeader("Accept", "application/json").GET().build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(unassociated.statusCode()).isEqualTo(409);
            assertThat(json.readTree(unassociated.body()).get("code").asText()).isEqualTo("PLAYER_NOT_READY");
            doReturn(new GameView(new GameView.Location("Hall", "Original permitted location"), Map.of())).when(views).view(alice.player());
            doReturn(new GameView(new GameView.Location("Private", "Bob-only fixture"), Map.of())).when(views).view(bob.player());
            assertThat(http.send(request("/api/realtime?token=" + alice.token(), null).GET().build(),
                    HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(401);
            assertThat(http.send(request("/api/realtime", null).header("Cookie", "session=" + alice.token()).GET().build(),
                    HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(401);
            for (String query : List.of("?playerId=" + bob.player().id(), "?world=secret", "?topic=all")) {
                assertThat(http.send(request("/api/realtime" + query, alice.token()).GET().build(), HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(400);
            }
            var rejectedBody = http.send(request("/api/realtime", alice.token()).method("GET", HttpRequest.BodyPublishers.ofString("{\"playerId\":\"other\"}")).build(), HttpResponse.BodyHandlers.ofString());
            assertThat(rejectedBody.statusCode()).isEqualTo(400);
            var duplicate = http.send(request("/api/realtime", alice.token()).header("Authorization", "Bearer " + bob.token()).GET().build(), HttpResponse.BodyHandlers.ofString());
            assertThat(duplicate.statusCode()).isEqualTo(401);
            assertThat(http.send(request("/api/realtime", alice.token()).method("HEAD", HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(405);
            assertThat(http.send(request("/api/realtime", alice.token()).POST(HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(405);
            var preflight = http.send(request("/api/realtime", null).header("Origin", "https://untrusted.example")
                    .header("Access-Control-Request-Method", "GET").header("Access-Control-Request-Headers", "authorization")
                    .method("OPTIONS", HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString());
            assertThat(preflight.statusCode()).isEqualTo(403);
            assertThat(preflight.headers().firstValue("Access-Control-Allow-Origin")).isEmpty();

            var first = http.send(request("/api/realtime", alice.token()).GET().build(), HttpResponse.BodyHandlers.ofInputStream());
            var second = http.send(request("/api/realtime", bob.token()).GET().build(), HttpResponse.BodyHandlers.ofInputStream());
            try (var a = new BufferedReader(new InputStreamReader(first.body())); var b = new BufferedReader(new InputStreamReader(second.body()))) {
                assertThat(first.statusCode()).isEqualTo(200);
                assertThat(first.headers().firstValue("Cache-Control")).contains("no-store");
                assertThat(first.headers().firstValue("X-Accel-Buffering")).contains("no");
                JsonNode aReady = event(a); JsonNode bReady = event(b);
                assertThat(aReady.get("type").asText()).isEqualTo("resync-required");
                assertThat(aReady.get("sequence").asLong()).isEqualTo(1);
                assertThat(aReady.get("streamId").asText()).isNotEqualTo(bReady.get("streamId").asText());
                assertThat(aReady.fieldNames()).toIterable().containsExactlyInAnyOrder("protocolVersion", "streamId", "sequence", "type", "notificationId", "emittedAt");
                UUID onlyAlice = UUID.randomUUID(); UUID both = UUID.randomUUID();
                hub.enqueue(new CommittedNotification(onlyAlice, Set.of(alice.player().id()))); // test-only producer
                hub.enqueue(new CommittedNotification(both, Set.of(alice.player().id(), bob.player().id())));
                JsonNode aSecond = event(a); JsonNode aThird = event(a);
                assertThat(aSecond.get("sequence").asLong()).isEqualTo(2);
                assertThat(aThird.get("sequence").asLong()).isEqualTo(3);
                assertThat(List.of(aSecond.get("notificationId").asText(), aThird.get("notificationId").asText()))
                        .containsExactlyInAnyOrder(onlyAlice.toString(), both.toString());
                JsonNode bobNotice = event(b);
                assertThat(bobNotice.get("notificationId").asText()).isEqualTo(both.toString());
                assertThat(bobNotice.get("sequence").asLong()).isEqualTo(2);
                UUID previous = UUID.fromString(aReady.get("streamId").asText()); hub.unsubscribe(previous);
                // Test-only view source simulates a change missed while disconnected; no gameplay rules.
                doReturn(new GameView(new GameView.Location("Hall", "Latest permitted location"), Map.of())).when(views).view(alice.player());
                hub.enqueue(new CommittedNotification(UUID.randomUUID(), Set.of(alice.player().id())));
                var resumed = http.send(request("/api/realtime", alice.token()).header("Last-Event-ID", previous + ":3").GET().build(), HttpResponse.BodyHandlers.ofInputStream());
                try (var returned = new BufferedReader(new InputStreamReader(resumed.body()))) {
                    JsonNode ready = event(returned);
                    assertThat(ready.get("type").asText()).isEqualTo("resync-required");
                    assertThat(ready.get("sequence").asLong()).isEqualTo(1);
                    assertThat(ready.get("streamId").asText()).isNotEqualTo(previous.toString());
                    var restored = http.send(request("/api/game/view", alice.token()).setHeader("Accept", "application/json").GET().build(),
                            HttpResponse.BodyHandlers.ofString());
                    assertThat(restored.statusCode()).isEqualTo(200);
                    assertThat(json.readTree(restored.body()).path("location").path("description").asText()).isEqualTo("Latest permitted location");
                    assertThat(restored.body()).doesNotContain("Bob-only fixture");
                    var extra = http.send(request("/api/realtime", alice.token()).GET().build(), HttpResponse.BodyHandlers.ofInputStream());
                    try (var extraBody = extra.body()) {
                        assertThat(http.send(request("/api/realtime", alice.token()).GET().build(), HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(429);
                    }
                    sessions.revoke(alice.token());
                    hub.maintain();
                    assertThat(event(returned)).isNull();
                }
                assertThat(http.send(request("/api/realtime", alice.token()).GET().build(), HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(401);
                hub.unsubscribe(UUID.fromString(bReady.get("streamId").asText()));
            }
        }
    }

    private JsonNode event(BufferedReader reader) throws Exception {
        try (var executor = Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().factory())) {
            var future = executor.submit(() -> {
                String line; String data = null;
                while ((line = reader.readLine()) != null) {
                    if (line.startsWith("data:")) data = line.substring(5);
                    if (line.isEmpty() && data != null) return json.readTree(data);
                }
                return null;
            });
            try { return future.get(5, TimeUnit.SECONDS); }
            catch (TimeoutException timeout) { future.cancel(true); reader.close(); throw timeout; }
        }
    }
}
