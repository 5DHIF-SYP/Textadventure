package at.htl.textadventure.api;

import at.htl.textadventure.TextadventureApplication;
import at.htl.textadventure.application.AdminWorldService;
import at.htl.textadventure.application.session.PlayerSessionService;
import at.htl.textadventure.support.TestContent;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Testcontainers
class AdminWorldIntegrationTest {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    @Test
    void onlyVerifiedAdminsCanReloadOrAtomicallyResetWorld(@TempDir Path content) throws Exception {
        TestContent.copyWorldTo(content);
        var source = content.resolve("world.yaml");
        var original = Files.readString(source);
        try (var app = new SpringApplicationBuilder(TextadventureApplication.class).run(
                "--server.port=0", "--app.world-content.path=" + content, "--game.timeline.enabled=false",
                "--spring.datasource.url=" + POSTGRES.getJdbcUrl(),
                "--spring.datasource.username=" + POSTGRES.getUsername(),
                "--spring.datasource.password=" + POSTGRES.getPassword())) {
            var mvc = MockMvcBuilders.webAppContextSetup((WebApplicationContext) app).build();
            var sessions = app.getBean(PlayerSessionService.class);
            var admin = sessions.signIn((user, password) -> "a".repeat(64), "SNEELD22", "test", "Admin");
            var secondAdmin = sessions.signIn((user, password) -> "b".repeat(64), "trelud22", "test", "Steward");
            var ordinary = sessions.signIn((user, password) -> "c".repeat(64), "student", "test", "trelud22");
            var guest = sessions.create("sneeld22");
            String bearer = "Bearer " + admin.token();
            String reset = "{\"confirmation\":\"RESET\"}";

            assertThat(admin.admin()).isTrue();
            assertThat(sessions.authenticate(secondAdmin.token()).admin()).isTrue();
            assertThat(ordinary.admin()).isFalse();
            mvc.perform(post("/api/admin/world/reload")).andExpect(status().isUnauthorized());
            for (var session : new String[]{ordinary.token(), guest.token()}) {
                mvc.perform(post("/api/admin/world/reload").header("Authorization", "Bearer " + session))
                        .andExpect(status().isForbidden());
                mvc.perform(post("/api/admin/world/reset").header("Authorization", "Bearer " + session)
                        .contentType("application/json").content(reset)).andExpect(status().isForbidden());
            }
            mvc.perform(post("/api/admin/world/reset").header("Authorization", bearer))
                    .andExpect(status().isBadRequest());
            mvc.perform(get("/api/sessions/current").header("Authorization", bearer))
                    .andExpect(jsonPath("$.admin").value(true));
            mvc.perform(post("/api/game/start").header("Authorization", bearer)).andExpect(status().isNoContent());
            var jdbc = app.getBean(JdbcTemplate.class);
            try (var connection = jdbc.getDataSource().getConnection(); var statement = connection.createStatement()) {
                connection.setAutoCommit(false);
                statement.execute("LOCK TABLE player_state IN ACCESS SHARE MODE");
                mvc.perform(post("/api/admin/world/reset").header("Authorization", bearer)
                        .contentType("application/json").content(reset)).andExpect(status().isConflict());
                connection.rollback();
            }
            jdbc.update("UPDATE player_state SET current_tile_key = 'main-hall-1-0' WHERE player_id = ?", admin.player().id());
            var anchor = jdbc.queryForMap("SELECT * FROM world_clock");
            Files.writeString(source, original.replace("Regression School", "Updated school"));
            mvc.perform(post("/api/admin/world/reload").header("Authorization", bearer)).andExpect(status().isNoContent());
            assertThat(jdbc.queryForObject("SELECT name FROM world_definition", String.class)).isEqualTo("Updated school");
            assertThat(jdbc.queryForObject("SELECT current_tile_key FROM player_state", String.class)).isEqualTo("main-hall-1-0");
            assertThat(jdbc.queryForMap("SELECT * FROM world_clock")).isEqualTo(anchor);

            Files.writeString(source, "invalid: [");
            mvc.perform(post("/api/admin/world/reset").header("Authorization", bearer)
                    .contentType("application/json").content(reset)).andExpect(status().isUnprocessableEntity());
            Files.writeString(source, original);
            jdbc.execute("CREATE FUNCTION fail_clock() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'clock test'; END; $$");
            jdbc.execute("CREATE TRIGGER fail_clock BEFORE INSERT ON world_clock FOR EACH ROW EXECUTE FUNCTION fail_clock()");
            var service = app.getBean(AdminWorldService.class);
            var handle = sessions.openHandle(admin.token());
            assertThatThrownBy(() -> service.refresh(handle, true, "RESET")).isInstanceOf(DataAccessException.class);
            assertThat(jdbc.queryForObject("SELECT count(*) FROM player_identity", Integer.class)).isEqualTo(4);
            assertThat(jdbc.queryForObject("SELECT name FROM world_definition", String.class)).isEqualTo("Updated school");
            assertThat(jdbc.queryForMap("SELECT * FROM world_clock")).isEqualTo(anchor);
            jdbc.execute("DROP TRIGGER fail_clock ON world_clock");

            mvc.perform(post("/api/admin/world/reset").header("Authorization", bearer)
                    .contentType("application/json").content(reset)).andExpect(status().isNoContent());
            assertThat(jdbc.queryForObject("SELECT count(*) FROM player_identity", Integer.class)).isZero();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM player_state", Integer.class)).isZero();
            assertThat(jdbc.queryForObject("SELECT name FROM world_definition", String.class)).isEqualTo("Regression School");
            assertThat(jdbc.queryForMap("SELECT * FROM world_clock")).isNotEqualTo(anchor);
            assertThat(jdbc.queryForObject("SELECT count(*) FROM flyway_schema_history WHERE success", Integer.class)).isEqualTo(9);
            mvc.perform(post("/api/admin/world/reset").header("Authorization", bearer)
                    .contentType("application/json").content(reset)).andExpect(status().isUnauthorized());
            assertThat(sessions.signIn((user, password) -> "a".repeat(64), "sneeld22", "test", "Admin").admin()).isTrue();
        }
    }
}
