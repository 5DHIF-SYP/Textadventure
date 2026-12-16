package at.htl.textadventure.persistence;

import at.htl.textadventure.TextadventureApplication;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.*;
import java.util.UUID;
import static org.assertj.core.api.Assertions.*;

@Testcontainers
class GameplayUpgradeIntegrationTest {
    @Container static final PostgreSQLContainer<?> POSTGRES=new PostgreSQLContainer<>("postgres:17-alpine");
    @Test void e1103E1105PublishedV5SnapshotsUpgradeWithoutResetOrRewritingProgress() {
        Flyway.configure().dataSource(POSTGRES.getJdbcUrl(),POSTGRES.getUsername(),POSTGRES.getPassword()).target("5").load().migrate();
        var source=new DriverManagerDataSource(POSTGRES.getJdbcUrl(),POSTGRES.getUsername(),POSTGRES.getPassword());
        var jdbc=new JdbcTemplate(source); var transaction=new TransactionTemplate(new DataSourceTransactionManager(source));
        var player=UUID.randomUUID();
        var retired=UUID.randomUUID();
        String oldDefinitions="""
                {"items":[{"key":"chalk","name":"Chalk","description":"Old chalk","weight":0.1,"maxStack":1,"initialTileKey":null}],
                 "objects":[{"key":"board","name":"Board","description":"Old board","tileKey":"start","lookText":null}],
                 "npcs":[{"key":"teacher","name":"Teacher","description":"Old teacher","initialTileKey":"start","dialogKey":null}],
                 "dialogs":[],"recipes":[],"quests":[{"key":"old-quest","name":"Old quest","assignedByNpcKey":"teacher","objectives":[
                 {"key":"find","description":"Find chalk","objectiveType":"HAVE_ITEM","targetKey":"chalk","requiredAmount":1},
                 {"key":"return","description":"Return","objectiveType":"INTERACT_WITH_NPC","targetKey":"teacher","requiredAmount":1}]}]}
                """;
        transaction.executeWithoutResult(status -> {
            jdbc.update("INSERT INTO world_definition VALUES ('old','Old world','Old world','start')");
            jdbc.update("INSERT INTO room_definition VALUES ('old','hall','Hall','Hall')");
            jdbc.update("INSERT INTO tile_definition VALUES ('old','start','hall',0,0,0,'Start',true)");
            jdbc.update("INSERT INTO shared_world VALUES ('old')");
            jdbc.update("INSERT INTO player_state VALUES (?,'old','Alice','start',7)",player);
            jdbc.update("INSERT INTO gameplay_content(world_key,definitions) VALUES ('old',?::jsonb)",oldDefinitions);
            jdbc.update("INSERT INTO world_game_state VALUES ('old',?::jsonb)","{\"itemsByTile\":{},\"npcTileKeys\":{\"teacher\":\"start\"},\"seededItems\":[\"chalk\"],\"seededNpcs\":[\"teacher\"]}");
            jdbc.update("INSERT INTO player_game_state VALUES (?,?::jsonb)",player,"{\"inventory\":{\"chalk\":1},\"dialogNodes\":{}}");
            jdbc.update("INSERT INTO player_quest_progress VALUES (?,'old-quest','ACTIVE','[\"find\"]'::jsonb)",player);
            jdbc.update("INSERT INTO player_identity (id, player_name) VALUES (?, 'Retired')", retired);
            jdbc.update("INSERT INTO player_session VALUES (?, ?, now(), now() + interval '1 day')", "e".repeat(64), retired);
            jdbc.update("INSERT INTO player_state VALUES (?, 'old', 'Retired', 'start', 1)", retired);
            jdbc.update("INSERT INTO player_game_state VALUES (?, '{\"inventory\":{\"chalk\":1},\"dialogNodes\":{}}'::jsonb)", retired);
        });
        String oldSnapshot=jdbc.queryForObject("SELECT snapshot::text FROM player_game_state WHERE player_id=?",String.class,player);
        try(var app=new SpringApplicationBuilder(TextadventureApplication.class).web(WebApplicationType.NONE)
                .run("--spring.datasource.url="+POSTGRES.getJdbcUrl(),"--spring.datasource.username="+POSTGRES.getUsername(),
                        "--spring.datasource.password="+POSTGRES.getPassword(),"--logging.level.root=WARN")) {
            assertThat(app.getBean(Flyway.class).info().applied()).hasSize(9);
            assertThat(jdbc.queryForObject("SELECT count(*) FROM player_session WHERE player_id = ?", Integer.class, retired)).isZero();
            var replacement = app.getBean(at.htl.textadventure.application.session.PlayerSessionService.class).create("Retired");
            assertThat(replacement.player().id()).isNotEqualTo(retired);
            app.getBean(at.htl.textadventure.application.GuestSessionCleanup.class).cleanup();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM player_identity WHERE id = ?", Integer.class, retired)).isZero();
            var store=app.getBean(GameplayStore.class); var players=app.getBean(PlayerStateRepository.class);
            app.getBean(TransactionTemplate.class).executeWithoutResult(status -> {
                var previous=players.findById(player).orElseThrow();
                var state=store.load(previous);
                assertThat(previous.version()).isEqualTo(7);
                assertThat(state.player().inventory()).containsEntry("chalk",1);
                assertThat(state.player().receivedDialogGrants()).isEmpty();
                assertThat(state.player().shownDialogNodes()).isEmpty();
                assertThat(state.player().story()).isEqualTo(at.htl.textadventure.engine.StoryProgress.empty());
                assertThat(state.world().openedObjects()).isEmpty();
                assertThat(state.world().claimedObjects()).isEmpty();
                assertThat(state.world().itemsOn("start")).containsEntry("chalk", 1);
                assertThat(store.content("old").events()).isEmpty();
                assertThat(store.content("old").objects().getFirst().allowedInteractions()).containsExactlyInAnyOrder("EXAMINE","USE");
                assertThat(store.quests(player).get("old-quest").completedObjectives()).containsExactly("find");
            });
            assertThat(jdbc.queryForObject("SELECT snapshot::text FROM player_game_state WHERE player_id=?",String.class,player)).isEqualTo(oldSnapshot);
        }
    }
}
