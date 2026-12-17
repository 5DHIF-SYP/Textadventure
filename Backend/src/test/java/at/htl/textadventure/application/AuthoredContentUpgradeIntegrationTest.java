package at.htl.textadventure.application;

import at.htl.textadventure.TextadventureApplication;
import at.htl.textadventure.application.game.GameCommandResult;
import at.htl.textadventure.application.session.PlayerSessionService;
import at.htl.textadventure.persistence.PlayerState;
import at.htl.textadventure.persistence.PlayerStateRepository;
import at.htl.textadventure.persistence.WorldDefinitionRepository;
import at.htl.textadventure.support.TestContent;
import at.htl.textadventure.time.GameClockAnchor;
import at.htl.textadventure.time.GameClockStore;
import at.htl.textadventure.worlddefinition.importer.WorldYamlLoader;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers
class AuthoredContentUpgradeIntegrationTest {
    @Container static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    private ConfigurableApplicationContext boot(Path source) {
        return new SpringApplicationBuilder(TextadventureApplication.class).web(WebApplicationType.NONE).run(
                "--spring.datasource.url=" + POSTGRES.getJdbcUrl(),
                "--spring.datasource.username=" + POSTGRES.getUsername(),
                "--spring.datasource.password=" + POSTGRES.getPassword(),
                "--app.world-content.path=" + source.toAbsolutePath());
    }

    @Test
    @DisplayName("E11-01/E11-05/E12-05: new authored content preserves published saves and never respawns collected items")
    void importsCurrentStoryOverPublishedGameplayWithoutResettingProgress() {
        String token;
        PlayerState saved;
        GameClockAnchor anchor;
        try (var app = boot(TestContent.gameplay())) {
            var session = app.getBean(PlayerSessionService.class).create("Returning player");
            token = session.token();
            app.getBean(GameStartService.class).start(session.player());
            var commands = app.getBean(GameCommandService.class);
            for (String command : new String[]{"talk to teacher", "take flashlight", "go east", "take chalk",
                    "go west", "talk to teacher", "go east"}) {
                assertThat(commands.submit(session.player(), command).outcome()).isEqualTo(GameCommandResult.Outcome.OK);
            }
            saved = app.getBean(PlayerStateRepository.class).findById(session.player().id()).orElseThrow();
            anchor = app.getBean(GameClockStore.class).find("main-world").orElseThrow();
        }
        Path authored = Path.of("../Story/content-yaml");
        try (var app = boot(authored)) {
            var player = app.getBean(PlayerSessionService.class).authenticate(token).player();
            app.getBean(GameStartService.class).start(player);
            var relocated=app.getBean(PlayerStateRepository.class).findById(player.id()).orElseThrow();
            assertThat(relocated.playerId()).isEqualTo(saved.playerId());
            assertThat(relocated.currentTileKey()).isEqualTo("main-hall-29-24");
            assertThat(relocated.version()).isEqualTo(saved.version()+1);
            var newcomer = app.getBean(PlayerSessionService.class).create("New player").player();
            app.getBean(GameStartService.class).start(newcomer);
            assertThat(app.getBean(PlayerStateRepository.class).findById(newcomer.id()).orElseThrow().currentTileKey())
                    .isEqualTo("eg-hallway-29-20");
            assertThat(app.getBean(GameClockStore.class).find("main-world")).contains(anchor);
            assertThat(app.getBean(WorldDefinitionRepository.class).findWorld("main-world").orElseThrow().name())
                    .isEqualTo(new WorldYamlLoader().load(authored).world().name());
            var commands = app.getBean(GameCommandService.class);
            assertThat(commands.submit(player, "inventory").inventory().items()).extracting(item -> item.key())
                    .contains("chalk", "flashlight");
            assertThat(commands.submit(player, "take chalk").outcome()).isEqualTo(GameCommandResult.Outcome.REJECTED);
            assertThat(app.getBean(JdbcTemplate.class).queryForObject(
                    "SELECT status FROM player_quest_progress WHERE player_id=? AND quest_key='find-chalk'",
                    String.class, player.id())).isEqualTo("COMPLETED");
            assertThat(app.getBean(JdbcTemplate.class).queryForObject("SELECT count(*) FROM story_compatibility_archive",Integer.class)).isEqualTo(1);
        }
    }
}
