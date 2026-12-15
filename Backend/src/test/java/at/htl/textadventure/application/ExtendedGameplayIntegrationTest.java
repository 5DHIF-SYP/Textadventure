package at.htl.textadventure.application;

import at.htl.textadventure.TextadventureApplication;
import at.htl.textadventure.application.game.*;
import at.htl.textadventure.application.session.PlayerSessionService;
import at.htl.textadventure.engine.RejectionCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.*;
import java.nio.file.*;
import java.time.*;
import static org.assertj.core.api.Assertions.*;

/** Real importer, engine, transactions, V6 and context restarts; story content is never edited. */
@Testcontainers
class ExtendedGameplayIntegrationTest {
    @Container static final PostgreSQLContainer<?> POSTGRES=new PostgreSQLContainer<>("postgres:17-alpine");
    private final MutableClock clock=new MutableClock();
    private boolean automaticTimeline;
    @TempDir Path content;
    private ConfigurableApplicationContext boot() {
        return new SpringApplicationBuilder(TextadventureApplication.class).web(WebApplicationType.NONE)
                .initializers(c -> c.getBeanFactory().registerSingleton("mechanicsTestClock",clock))
                .run("--spring.datasource.url="+POSTGRES.getJdbcUrl(),"--spring.datasource.username="+POSTGRES.getUsername(),
                        "--spring.datasource.password="+POSTGRES.getPassword(),"--logging.level.root=WARN","--game.timeline.enabled="+automaticTimeline,
                        "--game.timeline.tick-ms=50","--game.timeline.initial-delay-ms=0",
                        "--app.world-content.path="+content.toAbsolutePath());
    }
    @Test void e03E06E07E09E11AtomicGameplayEventsAndSchedulesSurviveRestartAndDowntime() throws Exception {
        try(var files=Files.list(Path.of("src/test/resources/gameplay"))) {
            for(var file:files.toList()) Files.copy(file,content.resolve(file.getFileName()));
        }
        String aliceToken;
        try(var app=boot()) {
            var sessions=app.getBean(PlayerSessionService.class);
            var alice=sessions.create("Alice"); aliceToken=alice.token();
            app.getBean(GameStartService.class).start(alice.player());
            var commands=app.getBean(GameCommandService.class); var views=app.getBean(GameViewService.class);
            var jdbc=app.getBean(JdbcTemplate.class);
            assertThat(views.view(alice.player()).directions().get(at.htl.textadventure.domain.Direction.EAST)).doesNotContain("Secret");
            assertThat(views.view(alice.player()).interactions()).contains("open Office Door","talk to Teacher","take Battery").doesNotContain("take Chalk");
            assertThat(commands.submit(alice.player(),"open door").code()).isEqualTo(RejectionCode.LOCKED);
            assertThat(commands.submit(alice.player(),"talk to teacher").message()).contains("Office Key","Quest updated").doesNotContain("Impossible");
            assertThat(commands.submit(alice.player(),"answer 2 to teacher").message()).contains("end the conversation");
            commands.submit(alice.player(),"talk to teacher");
            assertThat(jdbc.queryForObject("SELECT evaluated_count FROM player_event_progress WHERE event_key='never-fire'",Long.class)).isEqualTo(1);
            assertThat(jdbc.queryForObject("SELECT fired_count FROM player_event_progress WHERE event_key='never-fire'",Long.class)).isZero();
            assertThat(commands.submit(alice.player(),"go east").outcome()).isEqualTo(GameCommandResult.Outcome.OK);
            assertThat(commands.submit(alice.player(),"take chalk").message()).contains("Chalk signal.");
            commands.submit(alice.player(),"drop chalk");
            assertThat(commands.submit(alice.player(),"take chalk").message()).doesNotContain("Chalk signal.");
            commands.submit(alice.player(),"go west");
            // Arrange a full reward stack. Delivery must not consume chalk or complete the quest.
            jdbc.update("UPDATE player_game_state SET snapshot=jsonb_set(snapshot,'{inventory,badge}','1'::jsonb) WHERE player_id=?",alice.player().id());
            String saved=jdbc.queryForObject("SELECT snapshot::text FROM player_game_state WHERE player_id=?",String.class,alice.player().id());
            assertThat(commands.submit(alice.player(),"give chalk to teacher").code()).isEqualTo(RejectionCode.STACK_FULL);
            assertThat(jdbc.queryForObject("SELECT snapshot::text FROM player_game_state WHERE player_id=?",String.class,alice.player().id())).isEqualTo(saved);
            assertThat(jdbc.queryForObject("SELECT status FROM player_quest_progress WHERE player_id=?",String.class,alice.player().id())).isEqualTo("ACTIVE");
            commands.submit(alice.player(),"drop badge");
            try(var pool=java.util.concurrent.Executors.newFixedThreadPool(2)) {
                var first=pool.submit(() -> commands.submit(alice.player(),"give chalk to teacher"));
                var second=pool.submit(() -> commands.submit(alice.player(),"give chalk to teacher"));
                var outcomes=java.util.List.of(first.get(15,java.util.concurrent.TimeUnit.SECONDS),second.get(15,java.util.concurrent.TimeUnit.SECONDS));
                assertThat(outcomes).extracting(GameCommandResult::outcome).containsExactlyInAnyOrder(GameCommandResult.Outcome.OK,GameCommandResult.Outcome.REJECTED);
                assertThat(outcomes.stream().map(GameCommandResult::message).collect(java.util.stream.Collectors.joining())).contains("Quest completed","Quest event signal.");
            }
            assertThat(jdbc.queryForObject("SELECT (snapshot->'itemsByTile'->'hall'->>'token')::int FROM world_game_state",Integer.class)).isEqualTo(1);
            assertThat(commands.submit(alice.player(),"inventory").inventory().items()).extracting(i -> i.key()).contains("badge").doesNotContain("chalk");
            assertThat(commands.submit(alice.player(),"give chalk to teacher").outcome()).isEqualTo(GameCommandResult.Outcome.REJECTED);
            commands.submit(alice.player(),"take battery"); commands.submit(alice.player(),"go south");
            assertThat(commands.submit(alice.player(),"use battery on plaque").code()).isEqualTo(RejectionCode.NO_EFFECT);
            assertThat(commands.submit(alice.player(),"use battery on locker").message()).contains("Locker signal.");
            assertThat(views.view(alice.player()).interactions()).doesNotContain("open Locker");
            assertThat(views.view(alice.player()).objects()).anyMatch(o -> o.name().equals("Locker") && o.description().equals("The locker is open."));
            assertThat(commands.submit(alice.player(),"take heavy").code()).isEqualTo(RejectionCode.TOO_HEAVY);
            commands.submit(alice.player(),"go north");
            var bob=sessions.create("Bob"); app.getBean(GameStartService.class).start(bob.player());
            // Bob has no key; Alice's persisted unlock is shared.
            assertThat(commands.submit(bob.player(),"go east").outcome()).isEqualTo(GameCommandResult.Outcome.OK);
            commands.submit(alice.player(),"go south");
            clock.advance(10); // 12 game minutes; bell was due at 08:02.
            var timeline=app.getBean(WorldTimelineService.class);
            var tx=app.getBean(TransactionTemplate.class);
            assertThatThrownBy(() -> tx.executeWithoutResult(status -> { timeline.refresh("mechanics-world"); throw new IllegalStateException("rollback"); }))
                    .isInstanceOf(IllegalStateException.class);
            assertThat(jdbc.queryForObject("SELECT count(*) FROM world_event_progress",Integer.class)).isZero();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM player_event_inbox",Integer.class)).isZero();
            timeline.refresh("mechanics-world"); timeline.refresh("mechanics-world");
            assertThat(jdbc.queryForObject("SELECT count(*) FROM world_event_progress",Integer.class)).isEqualTo(1);
            assertThat(jdbc.queryForObject("SELECT (snapshot->'itemsByTile'->'yard'->>'battery')::int FROM world_game_state",Integer.class)).isEqualTo(1);
            assertThat(jdbc.queryForObject("SELECT count(*) FROM player_event_inbox WHERE player_id=?",Integer.class,alice.player().id())).isEqualTo(1);
            commands.submit(alice.player(),"time"); commands.submit(alice.player(),"show quests");
            assertThat(jdbc.queryForObject("SELECT count(*) FROM player_event_inbox WHERE player_id=?",Integer.class,alice.player().id())).isEqualTo(1);
            assertThat(commands.submit(alice.player(),"take battery").message()).contains("Bell signal.");
            assertThat(commands.submit(alice.player(),"drop battery").message()).doesNotContain("Bell signal.");
            // New story definitions and text edits import without respawning existing items/resetting progress.
            Files.writeString(content.resolve("items.yaml"),"- {key: note, name: Note, description: New content., weight: 0.1, stackable: false, maxStack: 1, initialTileKey: yard}\n",StandardOpenOption.APPEND);
            Files.writeString(content.resolve("quests.yaml"),Files.readString(content.resolve("quests.yaml")).replace("Find chalk.","Find the missing chalk."));
            Files.writeString(content.resolve("events.yaml"),Files.readString(content.resolve("events.yaml")).replace("Chalk signal.","New chalk signal."));
            Files.writeString(content.resolve("dialogs.yaml"),Files.readString(content.resolve("dialogs.yaml"))
                    .replace("    - {text: Leave, nextNodeKey: null}","    - {text: Leave, nextNodeKey: null}\n    - {text: New topic, nextNodeKey: new-topic}")
                    .replace("    text: Look in storage.","    text: Look in storage.\n    giveItems: [{itemKey: token, amount: 1}]")
                    + "  - key: new-topic\n    text: New story branch.\n    choices: []\n");
            var map=new at.htl.textadventure.worlddefinition.importer.WorldYamlLoader().load(content);
            var defs=new at.htl.textadventure.worlddefinition.importer.GameplayYamlLoader().load(content,map);
            app.getBean(WorldDefinitionSync.class).synchronizeGameplay(map,defs);
            assertThat(commands.submit(alice.player(),"take note").outcome()).isEqualTo(GameCommandResult.Outcome.OK);
            app.getBean(WorldDefinitionSync.class).synchronizeGameplay(map,defs);
            assertThat(commands.submit(alice.player(),"take note").outcome()).isEqualTo(GameCommandResult.Outcome.REJECTED);
            var unsafe=new at.htl.textadventure.worlddefinition.GameplayDefinitions(defs.items().stream().filter(i -> !i.key().equals("note")).toList(),defs.objects(),defs.npcs(),defs.dialogs(),defs.recipes(),defs.quests(),defs.events(),defs.schedules());
            assertThatThrownBy(() -> app.getBean(WorldDefinitionSync.class).synchronizeGameplay(map,unsafe)).isInstanceOf(IllegalArgumentException.class);
            var dialog=defs.dialogs().getFirst(); var firstNode=dialog.nodes().getFirst();
            var reordered=new java.util.ArrayList<>(firstNode.choices()); java.util.Collections.swap(reordered,0,1);
            var nodes=new java.util.ArrayList<>(dialog.nodes());
            nodes.set(0,new at.htl.textadventure.worlddefinition.DialogDefinition.Node(firstNode.key(),firstNode.text(),reordered,firstNode.giveItems()));
            var badRoutes=new at.htl.textadventure.worlddefinition.GameplayDefinitions(defs.items(),defs.objects(),defs.npcs(),
                    java.util.List.of(new at.htl.textadventure.worlddefinition.DialogDefinition(dialog.key(),nodes)),defs.recipes(),defs.quests(),defs.events(),defs.schedules());
            assertThatThrownBy(() -> app.getBean(WorldDefinitionSync.class).synchronizeGameplay(map,badRoutes))
                    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("stable dialogue choices");
        }
        clock.advance(50); // Downtime takes the clock past 09:00.
        automaticTimeline=true;
        try(var app=boot()) {
            var alice=app.getBean(PlayerSessionService.class).authenticate(aliceToken).player();
            var commands=app.getBean(GameCommandService.class); var jdbc=app.getBean(JdbcTemplate.class);
            assertThat(app.getBean(GameViewService.class).view(alice).npcs()).extracting(GameView.VisibleEntity::name).containsExactly("Teacher");
            org.awaitility.Awaitility.await().atMost(Duration.ofSeconds(5)).untilAsserted(() ->
                    assertThat(jdbc.queryForObject("SELECT (snapshot->'npcTileKeys'->>'teacher') FROM world_game_state",String.class)).isEqualTo("yard"));
            assertThat(commands.submit(alice,"answer 1 to teacher").message()).contains("Look in storage.");
            assertThat(commands.submit(alice,"talk to teacher").message()).doesNotContain("You receive","Quest updated","Quest completed");
            assertThat(commands.submit(alice,"look at locker").message()).contains("The locker is open.");
            assertThat(commands.submit(alice,"inventory").inventory().items()).extracting(i -> i.key()).contains("note","key","badge");
            assertThat(jdbc.queryForObject("SELECT status FROM player_quest_progress WHERE player_id=?",String.class,alice.id())).isEqualTo("COMPLETED");
            assertThat(jdbc.queryForObject("SELECT count(*) FROM world_event_progress",Integer.class)).isEqualTo(1);
            assertThat(jdbc.queryForObject("SELECT (snapshot->'npcTileKeys'->>'teacher') FROM world_game_state",String.class)).isEqualTo("yard");
        }
    }
    private static final class MutableClock extends Clock {
        private Instant now=Instant.parse("2026-01-01T00:00:00Z");
        void advance(long seconds) { now=now.plusSeconds(seconds); }
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return Clock.fixed(now,zone); }
        @Override public Instant instant() { return now; }
    }
}
