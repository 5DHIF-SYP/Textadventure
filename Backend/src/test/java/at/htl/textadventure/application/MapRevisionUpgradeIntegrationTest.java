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
class MapRevisionUpgradeIntegrationTest {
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
    @DisplayName("E11-01/E11-05/E12-05: a revised map imports over an existing campus save without a database reset")
    void revisedMapKeepsExistingSaves() throws IOException {
        String movedToken, keptToken;
        PlayerState movedBefore, keptBefore;
        GameClockAnchor anchor;
        // The published release bound the stairs to the previous lobby tile.
        try (var app = boot(previousCampus(), "--game.story.lower-landing=eg-hallway-30-22")) {
            assertThat(app.getBean(WorldDefinitionRepository.class).findTile("main-world", REMOVED_TILE)).isPresent();
            var sessions = app.getBean(PlayerSessionService.class);
            var moved = sessions.create("Lobby player");
            var kept = sessions.create("Hallway player");
            movedToken = moved.token();
            keptToken = kept.token();
            app.getBean(GameStartService.class).start(moved.player());
            app.getBean(GameStartService.class).start(kept.player());
            var players = app.getBean(PlayerStateRepository.class);
            var transactions = app.getBean(WorldTransactions.class);
            var start = players.findById(moved.player().id()).orElseThrow();
            movedBefore = transactions.inWorld("main-world", world -> players.savePosition(start.playerId(), world.worldKey(), REMOVED_TILE, start.version()));
            var other = players.findById(kept.player().id()).orElseThrow();
            keptBefore = transactions.inWorld("main-world", world -> players.savePosition(other.playerId(), world.worldKey(), KEPT_TILE, other.version()));
            anchor = app.getBean(GameClockStore.class).find("main-world").orElseThrow();
        }

        try (var app = boot(AUTHORED)) {
            var jdbc = app.getBean(JdbcTemplate.class);
            var definitions = app.getBean(WorldDefinitionRepository.class);
            var sessions = app.getBean(PlayerSessionService.class);
            var players = app.getBean(PlayerStateRepository.class);
            var moved = sessions.authenticate(movedToken).player();
            var kept = sessions.authenticate(keptToken).player();

            assertThat(definitions.findTile("main-world", REMOVED_TILE)).isEmpty();
            var relocated = players.findById(moved.id()).orElseThrow();
            assertThat(relocated.version()).isEqualTo(movedBefore.version() + 1);
            var target = definitions.findTile("main-world", relocated.currentTileKey()).orElseThrow();
            assertThat(target.roomKey()).isEqualTo("eg-hallway");
            assertThat(target.walkable()).isTrue();
            assertThat(players.findById(kept.id())).contains(keptBefore);

            // No saved reference may point at a tile that no longer exists.
            assertThat(jdbc.queryForObject("""
                    SELECT count(*) FROM world_game_state w, jsonb_object_keys(w.snapshot->'itemsByTile') tile
                    WHERE NOT EXISTS (SELECT 1 FROM tile_definition t WHERE t.world_key = w.world_key AND t.tile_key = tile)
                    """, Integer.class)).isZero();
            assertThat(jdbc.queryForObject("""
                    SELECT count(*) FROM world_game_state w, jsonb_each_text(w.snapshot->'npcTileKeys') npc
                    WHERE NOT EXISTS (SELECT 1 FROM tile_definition t WHERE t.world_key = w.world_key AND t.tile_key = npc.value)
                    """, Integer.class)).isZero();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM tile_connection_definition c WHERE NOT EXISTS "
                    + "(SELECT 1 FROM tile_definition t WHERE t.tile_key = c.to_tile_key)", Integer.class)).isZero();
            assertThat(app.getBean(GameClockStore.class).find("main-world")).contains(anchor);

            var commands = app.getBean(GameCommandService.class);
            app.getBean(GameStartService.class).start(moved);
            assertThat(commands.submit(moved, "look").outcome()).isEqualTo(GameCommandResult.Outcome.OK);
            var newcomer = sessions.create("New player").player();
            app.getBean(GameStartService.class).start(newcomer);
            assertThat(players.findById(newcomer.id()).orElseThrow().currentTileKey()).isEqualTo("main-hall-25-21");
        }

        // A second start against the same database is a no-op import.
        try (var app = boot(AUTHORED)) {
            var player = app.getBean(PlayerSessionService.class).authenticate(movedToken).player();
            assertThat(app.getBean(PlayerStateRepository.class).findById(player.id())).isPresent();
        }
    }
}
