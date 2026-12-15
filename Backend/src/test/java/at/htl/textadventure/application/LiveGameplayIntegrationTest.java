package at.htl.textadventure.application;

import at.htl.textadventure.TextadventureApplication;
import at.htl.textadventure.application.game.GameCommandResult;
import at.htl.textadventure.application.session.PlayerSessionService;
import at.htl.textadventure.application.session.SchoolDirectory;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.*;
import java.nio.file.Path;
import java.util.concurrent.*;
import static org.assertj.core.api.Assertions.*;

/** Production migrations, importer, runtime and services; no test-only game adapter. */
@Testcontainers
class LiveGameplayIntegrationTest {
    @Container static final PostgreSQLContainer<?> POSTGRES=new PostgreSQLContainer<>("postgres:17-alpine");
    private static final SchoolDirectory SCHOOL = (username, password) -> "1".repeat(64);
    private ConfigurableApplicationContext boot() {
        return boot(POSTGRES.getJdbcUrl());
    }

    private ConfigurableApplicationContext boot(String jdbcUrl) {
        return new SpringApplicationBuilder(TextadventureApplication.class).web(WebApplicationType.NONE)
                .run("--spring.datasource.url="+jdbcUrl,"--spring.datasource.username="+POSTGRES.getUsername(),
                        "--spring.datasource.password="+POSTGRES.getPassword(),
                        "--app.world-content.path="+Path.of("src/test/resources/legacy-content").toAbsolutePath().normalize());
    }
    @Test void e0205E0504E0905E1004E1105ExecutesAndRestoresRealGameplay() throws Exception {
        java.util.UUID aliceId;
        try(var app=boot()) {
            var sessions=app.getBean(PlayerSessionService.class);
            var alice=sessions.signIn(SCHOOL, "student", "test", "Alice"); aliceId=alice.player().id();
            var start=app.getBean(GameStartService.class); start.start(alice.player());
            var commands=app.getBean(GameCommandService.class);
            var view=app.getBean(GameViewService.class).view(alice.player());
            assertThat(view.directions()).hasSize(4); assertThat(view.gameTime().date()).isNotBlank();
            assertThat(view.objects()).extracting(at.htl.textadventure.application.game.GameView.VisibleEntity::name)
                    .contains("Flashlight","Blackboard").doesNotContain("Chalk");
            assertThat(view.npcs()).extracting(at.htl.textadventure.application.game.GameView.VisibleEntity::name).containsExactly("The Teacher");
            assertThat(commands.submit(alice.player(),"show quests").details()).isEqualTo(new CommandDetails.ActiveQuests(java.util.List.of()));
            assertThat(commands.submit(alice.player(),"time").details()).isInstanceOf(CommandDetails.GameTimeResult.class);
            assertThat(commands.submit(alice.player(),"talk to teacher").message()).contains("Quest updated");
            assertThat(commands.submit(alice.player(),"answer 1 to teacher").message()).contains("Chalk", "Quest updated");
            assertThat(commands.submit(alice.player(),"give chalk to teacher").message()).contains("Quest completed");
            assertThat(commands.submit(alice.player(),"take flashlight").outcome()).isEqualTo(GameCommandResult.Outcome.OK);
            var before=commands.submit(alice.player(),"inventory").inventory();
            start.start(alice.player());
            assertThat(commands.submit(alice.player(),"inventory").inventory()).isEqualTo(before);
            assertThat(commands.submit(alice.player(),"fly to the moon").outcome()).isEqualTo(GameCommandResult.Outcome.REJECTED);
            // Both players compete for a unique dropped item under the production world lock.
            var bob=sessions.create("Bob"); start.start(bob.player());
            assertThat(commands.submit(bob.player(),"talk to teacher").message()).contains("Quest updated");
            assertThat(commands.submit(bob.player(),"answer 1 to teacher").message()).contains("Chalk", "Quest updated");
            assertThat(commands.submit(bob.player(),"give chalk to teacher").message()).contains("Quest completed");
            assertThat(commands.submit(bob.player(),"inventory").inventory().items()).noneMatch(item -> item.key().equals("chalk"));
            assertThat(app.getBean(JdbcTemplate.class).queryForObject("SELECT status FROM player_quest_progress WHERE player_id=? AND quest_key='find-chalk'",String.class,bob.player().id())).isEqualTo("COMPLETED");
            commands.submit(alice.player(),"drop flashlight");
            try(var pool=Executors.newFixedThreadPool(2)) {
                var first=pool.submit(() -> commands.submit(alice.player(),"take flashlight"));
                var second=pool.submit(() -> commands.submit(bob.player(),"take flashlight"));
                assertThat(java.util.List.of(first.get(15,TimeUnit.SECONDS).outcome(),second.get(15,TimeUnit.SECONDS).outcome()))
                        .containsExactlyInAnyOrder(GameCommandResult.Outcome.OK,GameCommandResult.Outcome.REJECTED);
            }
            commands.submit(alice.player(),"go east");
            assertThat(app.getBean(GameViewService.class).view(alice.player()).npcs()).isEmpty();
            assertThat(commands.submit(bob.player(),"go east").outcome()).isEqualTo(GameCommandResult.Outcome.OK);
            assertThat(app.getBean(GameViewService.class).view(bob.player()).players())
                    .contains(new at.htl.textadventure.application.game.GameView.VisiblePlayer("Alice"));
            assertThat(commands.submit(bob.player(),"show quests").details()).isEqualTo(new CommandDetails.ActiveQuests(java.util.List.of()));
            // A failure after a real save must roll back position, backpack and shared item changes.
            var jdbc=app.getBean(JdbcTemplate.class);
            var rollbackPlayer=commands.submit(alice.player(),"inventory").inventory().items().stream().anyMatch(item -> item.key().equals("flashlight"))
                    ? alice.player() : bob.player();
            String saved=jdbc.queryForObject("SELECT snapshot::text FROM player_game_state WHERE player_id=?",String.class,rollbackPlayer.id());
            var tx=app.getBean(TransactionTemplate.class);
            assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
                commands.submit(rollbackPlayer,"drop flashlight"); throw new IllegalStateException("test rollback");
            })).isInstanceOf(IllegalStateException.class);
            assertThat(jdbc.queryForObject("SELECT snapshot::text FROM player_game_state WHERE player_id=?",String.class,rollbackPlayer.id())).isEqualTo(saved);
        }
        // Full Spring context restart replays definitions, never runtime resets or item respawns.
        try(var app=boot()) {
            var alice=app.getBean(PlayerSessionService.class).signIn(SCHOOL, "student", "test", null).player();
            assertThat(alice.id()).isEqualTo(aliceId);
            app.getBean(GameStartService.class).start(alice);
            var commands=app.getBean(GameCommandService.class);
            var inventory=commands.submit(alice,"inventory").inventory();
            assertThat(inventory.items()).noneMatch(item -> item.key().equals("chalk"));
            assertThat(app.getBean(JdbcTemplate.class).queryForObject("SELECT status FROM player_quest_progress WHERE player_id=? AND quest_key='find-chalk'",String.class,alice.id())).isEqualTo("COMPLETED");
            assertThat(commands.submit(alice,"take chalk").outcome()).isEqualTo(GameCommandResult.Outcome.REJECTED);
            assertThat(app.getBean(GameViewService.class).view(alice).location().description()).isNotBlank();
        }
    }

    @Test void retiredGuestsLosePersonalProgressAndReturnHeldItemsToTheSharedWorld() throws Exception {
        try (var connection = java.sql.DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             var statement = connection.createStatement()) {
            statement.execute("CREATE DATABASE guest_game");
        }
        try (var app = boot(POSTGRES.getJdbcUrl().replace("/" + POSTGRES.getDatabaseName(), "/guest_game"))) {
            var sessions = app.getBean(PlayerSessionService.class);
            var start = app.getBean(GameStartService.class);
            var commands = app.getBean(GameCommandService.class);
            var guest = sessions.create("Temporary explorer");
            start.start(guest.player());
            assertThat(commands.submit(guest.player(), "take flashlight").outcome()).isEqualTo(GameCommandResult.Outcome.OK);
            assertThat(commands.submit(guest.player(), "go east").outcome()).isEqualTo(GameCommandResult.Outcome.OK);
            sessions.revoke(guest.token());

            var nextGuest = sessions.create("temporary explorer");
            start.start(nextGuest.player());
            assertThat(nextGuest.player().id()).isNotEqualTo(guest.player().id());
            assertThat(commands.submit(nextGuest.player(), "inventory").inventory().items()).isEmpty();
            assertThat(commands.submit(nextGuest.player(), "go east").outcome()).isEqualTo(GameCommandResult.Outcome.OK);
            app.getBean(GuestSessionCleanup.class).cleanup();
            assertThat(commands.submit(nextGuest.player(), "take flashlight").outcome()).isEqualTo(GameCommandResult.Outcome.OK);
            var jdbc = app.getBean(JdbcTemplate.class);
            assertThat(jdbc.queryForObject("SELECT count(*) FROM player_state WHERE player_id = ?",
                    Integer.class, guest.player().id())).isZero();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM player_identity WHERE id = ?",
                    Integer.class, guest.player().id())).isZero();
            // Return the shared fixture item to its original tile.
            assertThat(commands.submit(nextGuest.player(), "go west").outcome()).isEqualTo(GameCommandResult.Outcome.OK);
            assertThat(commands.submit(nextGuest.player(), "drop flashlight").outcome()).isEqualTo(GameCommandResult.Outcome.OK);
            sessions.revoke(nextGuest.token());
            app.getBean(GuestSessionCleanup.class).cleanup();
        }
    }
}
