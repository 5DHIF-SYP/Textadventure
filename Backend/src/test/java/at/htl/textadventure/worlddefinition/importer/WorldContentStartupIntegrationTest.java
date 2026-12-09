package at.htl.textadventure.worlddefinition.importer;

import at.htl.textadventure.TextadventureApplication;
import at.htl.textadventure.application.WorldDefinitionSync;
import at.htl.textadventure.application.WorldTransactions;
import at.htl.textadventure.application.session.PlayerSessionService;
import at.htl.textadventure.persistence.PlayerStateRepository;
import at.htl.textadventure.persistence.WorldDefinitionRepository;
import at.htl.textadventure.persistence.WorldImportRepository;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.*;

@Testcontainers
class WorldContentStartupIntegrationTest {
    @Container static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");
    @TempDir Path source;

    @BeforeAll
    static void migrations() {
        try (var ignored = start(null)) { }
    }

    @BeforeEach
    void fixture() throws Exception {
        // TEST ONLY: dedicated disposable PostgreSQL container; never deployment credentials.
        try (var connection = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             var statement = connection.createStatement()) {
            statement.execute("TRUNCATE TABLE world_definition CASCADE");
        }
        Files.copy(Path.of("src/test/resources/legacy-content/world.yaml"), source.resolve("world.yaml"));
        Files.copy(Path.of("src/test/resources/legacy-content/rooms.yaml"), source.resolve("rooms.yaml"));
    }

    @Test
    @DisplayName("E12-05: startup with no path remains disabled and introduces no content or demo player")
    void disabledByDefault() {
        try (var context = start(null)) {
            assertThat(context.getBean(JdbcTemplate.class).queryForObject("SELECT count(*) FROM world_definition", Integer.class)).isZero();
        }
    }

    @Test
    @DisplayName("E12-05/E11-01/E02-06: configured startup imports fixture files; restart updates definitions without resetting progress")
    void startupAndRestartPreserveProgress() throws Exception {
        at.htl.textadventure.application.session.IssuedPlayerSession session;
        at.htl.textadventure.persistence.PlayerState saved;
        at.htl.textadventure.time.GameClockAnchor clockAnchor;
        try (var context = start(source)) {
            var jdbc = context.getBean(JdbcTemplate.class);
            assertThat(jdbc.queryForObject("SELECT count(*) FROM tile_connection_definition", Integer.class)).isEqualTo(2);
            assertThat(jdbc.queryForObject("SELECT count(*) FROM player_state", Integer.class)).isZero();
            // A first startup must import the world BEFORE the clock runner enumerates it.
            clockAnchor = context.getBean(at.htl.textadventure.time.GameClockStore.class).find("main-world").orElseThrow();
            assertThat(clockAnchor.realDayDuration()).isEqualTo(java.time.Duration.ofMinutes(20));
            session = context.getBean(PlayerSessionService.class).create("Explorer");
            var player = context.getBean(WorldDefinitionSync.class).initializePlayer("main-world", session.player());
            saved = context.getBean(WorldTransactions.class).inWorld("main-world", world ->
                    context.getBean(PlayerStateRepository.class).savePosition(player.playerId(), world.worldKey(), "main-hall-1-0", player.version()));
        }
        var yaml = new org.yaml.snakeyaml.Yaml(new org.yaml.snakeyaml.constructor.SafeConstructor(new org.yaml.snakeyaml.LoaderOptions()));
        java.util.Map<String, Object> world = yaml.load(Files.readString(source.resolve("world.yaml")));
        world.put("name", "Updated World");
        var authoredTime = new java.util.LinkedHashMap<Object, Object>((java.util.Map<?, ?>) world.get("gameTime"));
        authoredTime.put("realSecondsPerGameDay", 2400);
        world.put("gameTime", authoredTime);
        Files.writeString(source.resolve("world.yaml"), yaml.dump(world));
        try (var context = start(source)) {
            assertThat(context.getBean(PlayerStateRepository.class).findById(session.player().id())).contains(saved);
            assertThat(context.getBean(WorldDefinitionRepository.class).findWorld("main-world").orElseThrow().name()).isEqualTo("Updated World");
            assertThat(context.getBean(PlayerSessionService.class).authenticate(session.token()).player()).isEqualTo(session.player());
            var time = context.getBean(TransactionTemplate.class).execute(status ->
                    context.getBean(WorldImportRepository.class).gameTime("main-world").orElseThrow());
            assertThat(time.realSecondsPerGameDay()).isEqualByComparingTo("2400");
            // Authored metadata edits do not overwrite effective configuration or persisted anchors.
            assertThat(context.getBean(at.htl.textadventure.time.GameClockStore.class).find("main-world")).contains(clockAnchor);
        }
    }

    @Test
    @DisplayName("E11-04/E12-05: malformed configured startup fails and preserves the previously imported definitions")
    void invalidStartupPreservesPreviousImport() throws Exception {
        try (var ignored = start(source)) { }
        Files.writeString(source.resolve("world.yaml"), Files.readString(source.resolve("world.yaml"))
                .replace("startTileKey: main-hall-0-0", "startTileKey: missing"));
        assertThatThrownBy(() -> start(source)).hasStackTraceContaining("startTileKey");
        try (var context = start(null)) {
            assertThat(context.getBean(WorldDefinitionRepository.class).findWorld("main-world").orElseThrow().startTileKey())
                    .isEqualTo("main-hall-0-0");
            assertThat(context.getBean(JdbcTemplate.class).queryForObject("SELECT count(*) FROM tile_definition", Integer.class)).isEqualTo(2);
        }
    }

    @Test
    @DisplayName("E12-05: an explicitly missing external directory prevents startup rather than skipping import")
    void missingSourceFailsStartup() {
        assertThatThrownBy(() -> start(source.resolve("missing"))).hasStackTraceContaining("world.yaml");
        try (var context = start(null)) {
            assertThat(context.getBean(JdbcTemplate.class).queryForObject("SELECT count(*) FROM world_definition", Integer.class)).isZero();
        }
    }

    private static ConfigurableApplicationContext start(Path path) {
        List<String> arguments = new ArrayList<>(List.of("--spring.datasource.url=" + POSTGRES.getJdbcUrl(),
                "--spring.datasource.username=" + POSTGRES.getUsername(), "--spring.datasource.password=" + POSTGRES.getPassword(),
                "--logging.level.root=WARN", "--spring.main.banner-mode=off"));
        if (path != null) arguments.add("--app.world-content.path=" + path.toAbsolutePath());
        return new SpringApplicationBuilder(TextadventureApplication.class).web(WebApplicationType.NONE).run(arguments.toArray(String[]::new));
    }
}
