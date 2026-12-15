package at.htl.textadventure.application;

import at.htl.textadventure.TextadventureApplication;
import at.htl.textadventure.application.game.GameCommandResult;
import at.htl.textadventure.application.game.GameView;
import at.htl.textadventure.application.session.PlayerSessionService;
import at.htl.textadventure.domain.player.PlayerIdentity;
import at.htl.textadventure.engine.RejectionCode;
import at.htl.textadventure.persistence.GameplayStore;
import at.htl.textadventure.persistence.PlayerStateRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.*;

/** E02-04/E10-01/E10-04/E11-04: production runtime, migrations and PostgreSQL. */
@Testcontainers
class SharedTileMovementIntegrationTest {
    @Container static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");
    @TempDir Path content;

    private ConfigurableApplicationContext boot() {
        return new SpringApplicationBuilder(TextadventureApplication.class).web(WebApplicationType.NONE).run(
                "--spring.datasource.url=" + POSTGRES.getJdbcUrl(),
                "--spring.datasource.username=" + POSTGRES.getUsername(),
                "--spring.datasource.password=" + POSTGRES.getPassword(),
                "--app.world-content.path=" + content.toAbsolutePath());
    }

    @Test void playersShareTilesDuringMovementRacesLogoutRollbackAndRestart() throws Exception {
        writeContent();
        String aliceToken;
        String bobToken;
        try (var app = boot()) {
            var sessions = app.getBean(PlayerSessionService.class);
            var alice = sessions.create("Alice"); aliceToken = alice.token();
            var bob = sessions.create("Bob"); bobToken = bob.token();
            var start = app.getBean(GameStartService.class);
            start.start(alice.player()); start.start(bob.player());
            var commands = app.getBean(GameCommandService.class);

            // Both start and ordinary destinations may be shared.
            assertPosition(app, alice.player(), "west"); assertPosition(app, bob.player(), "west");
            assertOk(commands.submit(alice.player(), "go east"));
            assertOk(commands.submit(bob.player(), "go east"));
            assertPosition(app, alice.player(), "center"); assertPosition(app, bob.player(), "center");
            assertThat(app.getBean(GameViewService.class).view(alice.player()).players())
                    .containsExactly(new GameView.VisiblePlayer("Bob"));
            assertThat(app.getBean(GameViewService.class).view(bob.player()).players())
                    .containsExactly(new GameView.VisiblePlayer("Alice"));

            var offline = sessions.signIn((username, password) -> "b".repeat(64), "offline", "test", "Offline");
            start.start(offline.player());
            assertOk(commands.submit(offline.player(), "go east"));
            sessions.revoke(offline.token());
            assertOk(commands.submit(bob.player(), "go west"));
            assertOk(commands.submit(bob.player(), "go east"));
            assertPosition(app, offline.player(), "center");
            assertNoPlayerObstacles(app, alice.player());

            // Two different connections enter the same destination concurrently, already occupied by Offline.
            assertOk(commands.submit(alice.player(), "go west"));
            assertOk(commands.submit(bob.player(), "go east"));
            assertThat(race(() -> commands.submit(alice.player(), "go east"),
                    () -> commands.submit(bob.player(), "go west")))
                    .extracting(GameCommandResult::outcome).containsOnly(GameCommandResult.Outcome.OK);
            assertPosition(app, alice.player(), "center"); assertPosition(app, bob.player(), "center");

            // Players can also pass each other while exchanging adjacent positions.
            assertOk(commands.submit(alice.player(), "go west"));
            assertThat(race(() -> commands.submit(alice.player(), "go east"),
                    () -> commands.submit(bob.player(), "go west")))
                    .extracting(GameCommandResult::outcome).containsOnly(GameCommandResult.Outcome.OK);
            assertPosition(app, alice.player(), "center"); assertPosition(app, bob.player(), "west");

            var players = app.getBean(PlayerStateRepository.class);
            var before = players.findById(alice.player().id()).orElseThrow();
            assertThat(commands.submit(alice.player(), "go north").code()).isEqualTo(RejectionCode.MOVE_BLOCKED);
            assertThat(commands.submit(alice.player(), "go south").code()).isEqualTo(RejectionCode.MOVE_BLOCKED);
            assertThat(players.findById(alice.player().id())).contains(before);
            assertThatThrownBy(() -> app.getBean(TransactionTemplate.class).executeWithoutResult(status -> {
                assertOk(commands.submit(alice.player(), "go east"));
                throw new IllegalStateException("test rollback");
            })).isInstanceOf(IllegalStateException.class);
            assertThat(players.findById(alice.player().id())).contains(before);

            // Sharing a tile must not allow duplicate ownership of a unique item.
            assertOk(commands.submit(bob.player(), "go east"));
            assertThat(race(() -> commands.submit(alice.player(), "take shared relic"),
                    () -> commands.submit(bob.player(), "take shared relic")))
                    .extracting(GameCommandResult::outcome)
                    .containsExactlyInAnyOrder(GameCommandResult.Outcome.OK, GameCommandResult.Outcome.REJECTED);
            assertOwnedOnce(app, alice.player(), bob.player());
        }

        try (var app = boot()) {
            var sessions = app.getBean(PlayerSessionService.class);
            var alice = sessions.authenticate(aliceToken).player();
            var bob = sessions.authenticate(bobToken).player();
            assertPosition(app, alice, "center"); assertPosition(app, bob, "center");
            app.getBean(GameStartService.class).start(alice);
            assertPosition(app, alice, "center");
            assertOwnedOnce(app, alice, bob);
            assertNoPlayerObstacles(app, alice);
            var commands = app.getBean(GameCommandService.class);
            assertOk(commands.submit(alice, "go west"));
            assertOk(commands.submit(alice, "go east"));
            assertPosition(app, alice, "center"); assertPosition(app, bob, "center");
            assertThat(app.getBean(GameViewService.class).view(alice).players())
                    .containsExactly(new GameView.VisiblePlayer("Bob"), new GameView.VisiblePlayer("Offline"));
        }
    }

    private static void assertOk(GameCommandResult result) { assertThat(result.outcome()).isEqualTo(GameCommandResult.Outcome.OK); }

    private static void assertPosition(ConfigurableApplicationContext app, PlayerIdentity player, String tile) {
        assertThat(app.getBean(PlayerStateRepository.class).findById(player.id()).orElseThrow().currentTileKey()).isEqualTo(tile);
    }

    private static void assertNoPlayerObstacles(ConfigurableApplicationContext app, PlayerIdentity player) {
        app.getBean(TransactionTemplate.class).executeWithoutResult(status -> {
            var saved = app.getBean(PlayerStateRepository.class).findById(player.id()).orElseThrow();
            assertThat(app.getBean(GameplayStore.class).load(saved).world().occupiedTileKeys()).isEmpty();
        });
    }

    private static void assertOwnedOnce(ConfigurableApplicationContext app, PlayerIdentity alice, PlayerIdentity bob) {
        app.getBean(TransactionTemplate.class).executeWithoutResult(status -> {
            var players = app.getBean(PlayerStateRepository.class);
            var store = app.getBean(GameplayStore.class);
            var first = store.load(players.findById(alice.id()).orElseThrow());
            var second = store.load(players.findById(bob.id()).orElseThrow());
            assertThat(first.player().inventory().getOrDefault("relic", 0)
                    + second.player().inventory().getOrDefault("relic", 0)).isEqualTo(1);
            assertThat(first.world().itemsOn("center")).isEmpty();
        });
    }

    private static List<GameCommandResult> race(Callable<GameCommandResult> first, Callable<GameCommandResult> second) throws Exception {
        var ready = new CountDownLatch(2);
        var launch = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var a = pool.submit(() -> { ready.countDown(); assertThat(launch.await(5, TimeUnit.SECONDS)).isTrue(); return first.call(); });
            var b = pool.submit(() -> { ready.countDown(); assertThat(launch.await(5, TimeUnit.SECONDS)).isTrue(); return second.call(); });
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            launch.countDown();
            return List.of(a.get(15, TimeUnit.SECONDS), b.get(15, TimeUnit.SECONDS));
        }
    }

    private void writeContent() throws Exception {
        Files.writeString(content.resolve("world.yaml"), """
                schemaVersion: 2
                worldKey: shared-tiles
                name: Shared Tile Test
                description: Isolated multiplayer regression world
                startTileKey: west
                """);
        Files.writeString(content.resolve("rooms.yaml"), """
                schemaVersion: 1
                rooms:
                  - key: hall
                    name: Hall
                    description: Test hall
                    tiles:
                      - {key: west, x: 0, y: 0, z: 0, description: West}
                      - {key: center, x: 1, y: 0, z: 0, description: Center}
                      - {key: east, x: 2, y: 0, z: 0, description: East}
                      - {key: wall, x: 1, y: -1, z: 0, description: Wall, walkable: false}
                    connections:
                      - {fromTileKey: west, direction: EAST, toTileKey: center}
                      - {fromTileKey: center, direction: WEST, toTileKey: west}
                      - {fromTileKey: center, direction: EAST, toTileKey: east}
                      - {fromTileKey: east, direction: WEST, toTileKey: center}
                      - {fromTileKey: center, direction: NORTH, toTileKey: wall}
                """);
        Files.writeString(content.resolve("items.yaml"), """
                schemaVersion: 1
                items:
                  - key: relic
                    name: Shared Relic
                    description: Unique item
                    weight: 1.0
                    stackable: false
                    maxStack: 1
                    initialTileKey: center
                """);
    }
}
