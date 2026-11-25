package at.htl.textadventure;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.actuate.health.HealthEndpoint;
import org.springframework.boot.actuate.health.Status;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;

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
            assertThat(context.getBean(Flyway.class).info().applied()).hasSize(1);
            assertThat(context.getBean(Flyway.class).info().pending()).isEmpty();
            // Production migrations create empty tables, never authored content or runtime seeds.
            assertThat(jdbc.queryForObject("SELECT count(*) FROM world_definition", Long.class)).isZero();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM shared_world", Long.class)).isZero();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM player_state", Long.class)).isZero();

            var health = context.getBean(HealthEndpoint.class);
            assertThat(health.healthForPath("readiness", "db").getStatus()).isEqualTo(Status.UP);
            assertThat(health.healthForPath("liveness", "db")).isNull();
        }
    }

    @Test
    @DisplayName("E11-03 / E12-01 (foundation): startup migrations run once and data survives application restart")
    void migrationsPreserveDataAcrossRestart() {
        var testMigration = Map.of("spring.flyway.locations", "classpath:db/test-migration");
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
    @DisplayName("E15-03: invalid database credentials fail startup instead of using an embedded database")
    void rejectsInvalidDatabaseCredentials() {
        assertThatThrownBy(() -> startApplication(Map.of("spring.datasource.username", "nonexistent_user")))
                .hasRootCauseInstanceOf(SQLException.class);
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
