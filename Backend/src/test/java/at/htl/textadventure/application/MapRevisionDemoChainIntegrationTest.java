package at.htl.textadventure.application;

import at.htl.textadventure.TextadventureApplication;
import at.htl.textadventure.application.game.GameCommandResult;
import at.htl.textadventure.application.session.PlayerSessionService;
import at.htl.textadventure.persistence.PlayerState;
import at.htl.textadventure.persistence.PlayerStateRepository;
import at.htl.textadventure.persistence.WorldDefinitionRepository;
import at.htl.textadventure.time.GameClockAnchor;
import at.htl.textadventure.time.GameClockStore;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A deployed database that holds the campus as published before the Map.md revision must
 * start against the revised rooms.yaml without a reset: removed tiles relocate their players,
 * ground items and NPCs, while sessions, inventories, quests and the clock are untouched.
 */
@Testcontainers
class MapRevisionDemoChainIntegrationTest {
    @Container static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");
    private static final Path AUTHORED = Path.of("../Story/content-yaml");
    private static final Path BEFORE_REVISION = Path.of("src/test/resources/content/campus-before-map-revision");
    // Lobby tile of the previous layout; the revised map folds that area into a single row.
    private static final String REMOVED_TILE = "eg-hallway-29-23";
    // Unchanged corridor in front of the gym on both layouts.
    private static final String KEPT_TILE = "eg-hallway-36-0";

    @TempDir Path previousCampus;

    private ConfigurableApplicationContext boot(Path source, String... extra) {
        var args = new java.util.ArrayList<>(java.util.List.of(
                "--spring.datasource.url=" + POSTGRES.getJdbcUrl(),
                "--spring.datasource.username=" + POSTGRES.getUsername(),
                "--spring.datasource.password=" + POSTGRES.getPassword(),
                "--app.world-content.path=" + source.toAbsolutePath()));
        args.addAll(java.util.List.of(extra));
        return new SpringApplicationBuilder(TextadventureApplication.class).web(WebApplicationType.NONE).run(args.toArray(String[]::new));
    }

    /** Current story files, with the five files the map revision changed restored to their published version. */
    private Path previousCampus() throws IOException {
        try (Stream<Path> files = Files.list(AUTHORED)) {
            for (Path file : files.toList()) Files.copy(file, previousCampus.resolve(file.getFileName()));
        }
        try (Stream<Path> files = Files.list(BEFORE_REVISION)) {
            for (Path file : files.toList()) Files.copy(file, previousCampus.resolve(file.getFileName()), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        return previousCampus;
    }

    @Test
    @DisplayName("E11-01/E12-05: demo save -> published campus -> revised map keeps progress on every step")
    void demoCampusAndRevisedMapChain() throws IOException {
        String token;
        try (var app = boot(at.htl.textadventure.support.TestContent.gameplay())) {
            var session = app.getBean(PlayerSessionService.class).create("Veteran");
            token = session.token();
            app.getBean(GameStartService.class).start(session.player());
            var commands = app.getBean(GameCommandService.class);
            for (String command : new String[]{"talk to teacher", "take flashlight", "go east", "take chalk", "go west", "talk to teacher"})
                assertThat(commands.submit(session.player(), command).outcome()).isEqualTo(GameCommandResult.Outcome.OK);
        }
        try (var app = boot(previousCampus(), "--game.story.lower-landing=eg-hallway-30-22")) {
            var player = app.getBean(PlayerSessionService.class).authenticate(token).player();
            assertThat(app.getBean(PlayerStateRepository.class).findById(player.id()).orElseThrow().currentTileKey()).isEqualTo("main-hall-29-24");
        }
        try (var app = boot(AUTHORED)) {
            var player = app.getBean(PlayerSessionService.class).authenticate(token).player();
            assertThat(app.getBean(PlayerStateRepository.class).findById(player.id()).orElseThrow().currentTileKey()).isEqualTo("main-hall-25-21");
            var commands = app.getBean(GameCommandService.class);
            assertThat(commands.submit(player, "inventory").inventory().items()).extracting(item -> item.key()).contains("chalk", "flashlight");
            assertThat(commands.submit(player, "look").outcome()).isEqualTo(GameCommandResult.Outcome.OK);
            assertThat(app.getBean(JdbcTemplate.class).queryForObject(
                    "SELECT status FROM player_quest_progress WHERE player_id=? AND quest_key='find-chalk'", String.class, player.id())).isEqualTo("COMPLETED");
            assertThat(app.getBean(JdbcTemplate.class).queryForObject("SELECT count(*) FROM story_compatibility_archive", Integer.class)).isEqualTo(1);
        }
    }
}
