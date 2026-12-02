package at.htl.textadventure;

import at.htl.textadventure.persistence.PlayerState;
import at.htl.textadventure.persistence.PlayerStateRepository;
import at.htl.textadventure.persistence.RoomDefinition;
import at.htl.textadventure.persistence.SharedWorldRepository;
import at.htl.textadventure.persistence.TileDefinition;
import at.htl.textadventure.persistence.WorldDefinition;
import at.htl.textadventure.persistence.WorldDefinitionRepository;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.actuate.health.HealthEndpoint;
import org.springframework.boot.actuate.health.Status;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Testcontainers
class TextadventureApplicationTests {

    @Container
    private final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Test
    @DisplayName("E12-01 (foundation) / E15-07: startup connects to PostgreSQL and readiness includes the database")
    void startsWithPostgreSqlAndFlyway() {
        try (var context = startApplication(Map.of())) {
            var jdbc = context.getBean(JdbcTemplate.class);
            assertThat(jdbc.queryForObject("SELECT 1", Integer.class)).isEqualTo(1);
            assertThat(jdbc.queryForObject("SELECT current_database()", String.class))
                    .isEqualTo(postgres.getDatabaseName());
            assertThat(context.getBean(Flyway.class).info().applied()).hasSize(5);
            assertThat(context.getBean(Flyway.class).info().pending()).isEmpty();
            // Production migrations create empty tables, never authored content or runtime seeds.
            assertThat(jdbc.queryForObject("SELECT count(*) FROM world_definition", Long.class)).isZero();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM shared_world", Long.class)).isZero();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM player_state", Long.class)).isZero();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM player_identity", Integer.class)).isZero();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM player_session", Integer.class)).isZero();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM world_clock", Integer.class)).isZero();

            var health = context.getBean(HealthEndpoint.class);
            assertThat(health.healthForPath("readiness", "db").getStatus()).isEqualTo(Status.UP);
            assertThat(health.healthForPath("liveness", "db")).isNull();
        }
    }

    @Test
    @DisplayName("E11-03 / E12-01 (foundation): startup migrations run once and data survives application restart")
    void migrationsPreserveDataAcrossRestart() {
        var testMigration = Map.of("spring.flyway.locations", "classpath:db/test-migration",
                "game.clock.initialize-on-startup", "false");
        try (var context = startApplication(testMigration)) {
            var jdbc = context.getBean(JdbcTemplate.class);
            jdbc.update("INSERT INTO database_probe (id, note) VALUES (?, ?)", 1, "kept across restart");
            assertThat(context.getBean(Flyway.class).info().applied()).hasSize(1);
            assertThatThrownBy(() -> context.getBean(Flyway.class).clean())
                    .hasMessageContaining("cleanDisabled");
        }

        try (var context = startApplication(testMigration)) {
            var jdbc = context.getBean(JdbcTemplate.class);
            assertThat(jdbc.queryForObject("SELECT note FROM database_probe WHERE id = 1", String.class))
                    .isEqualTo("kept across restart");
            assertThat(jdbc.queryForObject("SELECT count(*) FROM database_probe", Integer.class)).isEqualTo(1);
            assertThat(context.getBean(Flyway.class).info().applied()).hasSize(1);
            assertThat(context.getBean(Flyway.class).info().pending()).isEmpty();
        }
    }

    @Test
    @DisplayName("E08-05/E11-01/E11-03/E11-05: additive session/clock migrations preserve applied V1 and player state")
    void laterMigrationsPreserveExistingWorldAndPlayerState() {
        String worldKey = "upgrade-world";
        UUID playerId = UUID.randomUUID();
        PlayerState saved;
        Integer originalChecksum;
        try (var context = startApplication(Map.of("spring.flyway.target", "1",
                "game.clock.initialize-on-startup", "false"))) {
            var definitions = context.getBean(WorldDefinitionRepository.class);
            var worlds = context.getBean(SharedWorldRepository.class);
            var players = context.getBean(PlayerStateRepository.class);
            var transaction = context.getBean(TransactionTemplate.class);
            saved = transaction.execute(status -> {
                definitions.upsertWorld(new WorldDefinition(worldKey, "Existing world", "World text", "start"));
                definitions.upsertRoom(new RoomDefinition(worldKey, "hall", "Existing hall", "Room text"));
                definitions.upsertTile(new TileDefinition(worldKey, "start", "hall", 0, 0, 0, "Start", true));
                definitions.upsertTile(new TileDefinition(worldKey, "saved", "hall", 1, 0, 0, "Saved tile", true));
                worlds.createIfAbsent(worldKey);
                players.createIfAbsent(playerId, worldKey, "Existing player", "start");
                return players.savePosition(playerId, worldKey, "saved", 0);
            });
            assertThat(context.getBean(Flyway.class).info().applied()).hasSize(1);
            originalChecksum = context.getBean(JdbcTemplate.class).queryForObject(
                    "SELECT checksum FROM flyway_schema_history WHERE version = '1' AND success", Integer.class);
        }

        try (var context = startApplication(Map.of())) {
            var jdbc = context.getBean(JdbcTemplate.class);
            assertThat(context.getBean(PlayerStateRepository.class).findById(playerId)).contains(saved);
            assertThat(context.getBean(WorldDefinitionRepository.class).findWorld(worldKey))
                    .contains(new WorldDefinition(worldKey, "Existing world", "World text", "start"));
            assertThat(context.getBean(WorldDefinitionRepository.class).findTile(worldKey, "saved"))
                    .contains(new TileDefinition(worldKey, "saved", "hall", 1, 0, 0, "Saved tile", true));
            assertThat(context.getBean(SharedWorldRepository.class).findByKey(worldKey)).isPresent();
            assertThat(context.getBean(Flyway.class).info().applied()).hasSize(5);
            assertThat(context.getBean(Flyway.class).info().pending()).isEmpty();
            assertThat(jdbc.queryForObject(
                    "SELECT checksum FROM flyway_schema_history WHERE version = '1' AND success", Integer.class))
                    .isEqualTo(originalChecksum);
            assertThat(jdbc.queryForObject("SELECT count(*) FROM player_identity", Integer.class)).isZero();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM player_session", Integer.class)).isZero();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM world_clock WHERE world_key = ?",
                    Integer.class, worldKey)).isEqualTo(1);
        }
    }

    @Test
    @DisplayName("E15-03: invalid database credentials fail startup instead of using an embedded database")
    void rejectsInvalidDatabaseCredentials() {
        assertThatThrownBy(() -> startApplication(Map.of("spring.datasource.username", "nonexistent_user")))
                .hasRootCauseInstanceOf(SQLException.class);
    }

    @Test
    @DisplayName("E08-05/E11-01/E12-05: published clock V3 upgrades to definition V4 without changing clock or player progress")
    void definitionMigrationPreservesPublishedClockV3() {
        var worldKey = "clock-v3-upgrade";
        var playerId = UUID.randomUUID();
        PlayerState player;
        at.htl.textadventure.time.GameClockAnchor clock;
        Integer checksum;
        try (var context = startApplication(Map.of("spring.flyway.target", "3"))) {
            var definitions = context.getBean(WorldDefinitionRepository.class);
            var players = context.getBean(PlayerStateRepository.class);
            player = context.getBean(TransactionTemplate.class).execute(status -> {
                definitions.upsertWorld(new WorldDefinition(worldKey, "Existing world", "Text", "start"));
                definitions.upsertRoom(new RoomDefinition(worldKey, "hall", "Hall", "Text"));
                definitions.upsertTile(new TileDefinition(worldKey, "start", "hall", 0, 0, 0, "Start", true));
                context.getBean(SharedWorldRepository.class).createIfAbsent(worldKey);
                return players.createIfAbsent(playerId, worldKey, "Existing player", "start");
            });
            context.getBean(at.htl.textadventure.time.GameClockService.class).initialize(worldKey);
            clock = context.getBean(at.htl.textadventure.time.GameClockStore.class).find(worldKey).orElseThrow();
            checksum = context.getBean(JdbcTemplate.class).queryForObject(
                    "SELECT checksum FROM flyway_schema_history WHERE version = '3' AND success", Integer.class);
        }
        try (var context = startApplication(Map.of())) {
            assertThat(context.getBean(Flyway.class).info().applied()).hasSize(5);
            assertThat(context.getBean(PlayerStateRepository.class).findById(playerId)).contains(player);
            assertThat(context.getBean(at.htl.textadventure.time.GameClockStore.class).find(worldKey)).contains(clock);
            assertThat(context.getBean(JdbcTemplate.class).queryForObject(
                    "SELECT checksum FROM flyway_schema_history WHERE version = '3' AND success", Integer.class)).isEqualTo(checksum);
            assertThat(context.getBean(JdbcTemplate.class).queryForObject(
                    "SELECT count(*) FROM world_time_definition", Integer.class)).isZero();
        }
    }

    private ConfigurableApplicationContext startApplication(Map<String, String> overrides) {
        var properties = new LinkedHashMap<String, String>();
        properties.put("spring.datasource.url", postgres.getJdbcUrl());
        properties.put("spring.datasource.username", postgres.getUsername());
        properties.put("spring.datasource.password", postgres.getPassword());
        properties.put("spring.datasource.hikari.connection-timeout", "2000");
        properties.put("spring.datasource.hikari.initialization-fail-timeout", "1000");
        properties.put("spring.main.banner-mode", "off");
        properties.putAll(overrides);

        String[] arguments = properties.entrySet().stream()
                .map(entry -> "--" + entry.getKey() + "=" + entry.getValue())
                .toArray(String[]::new);
        return new SpringApplicationBuilder(TextadventureApplication.class)
                .web(WebApplicationType.NONE)
                .run(arguments);
    }
}
