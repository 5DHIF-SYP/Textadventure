package at.htl.textadventure.config;

import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

class MigrationResourcesTest {
    @Test
    @DisplayName("E11-03 / E12-01: merged production migrations have unique Flyway versions")
    void productionMigrationVersionsAreUnique() throws Exception {
        var migrations = new PathMatchingResourcePatternResolver().getResources("classpath*:db/migration/V*__*.sql");
        var filenamePattern = Pattern.compile("V(.+?)__(.+)\\.sql");
        Map<MigrationVersion, List<String>> byVersion = new HashMap<>();
        List<String> filenames = new ArrayList<>();
        for (var migration : migrations) {
            String filename = migration.getFilename();
            var match = filenamePattern.matcher(filename);
            assertThat(match.matches()).as("versioned SQL migration filename: %s", filename).isTrue();
            filenames.add(filename);
            byVersion.computeIfAbsent(MigrationVersion.fromVersion(match.group(1)), ignored -> new ArrayList<>())
                    .add(filename);
        }
        assertThat(filenames).contains("V1__world_and_player_persistence.sql", "V2__create_player_sessions.sql",
                "V3__create_world_clock.sql", "V4__world_definition_import.sql");
        assertThat(byVersion).allSatisfy((version, files) ->
                assertThat(files).as("SQL files for Flyway version %s", version).hasSize(1));
    }
}
