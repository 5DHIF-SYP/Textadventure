package at.htl.textadventure.application;

import at.htl.textadventure.TextadventureApplication;
import at.htl.textadventure.application.game.*;
import at.htl.textadventure.application.session.PlayerSessionService;
import at.htl.textadventure.command.GameCommand;
import at.htl.textadventure.domain.Direction;
import at.htl.textadventure.domain.player.PlayerIdentity;
import at.htl.textadventure.engine.*;
import at.htl.textadventure.persistence.GameplayStore;
import at.htl.textadventure.persistence.PlayerStateRepository;
import at.htl.textadventure.time.GameClockStore;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.*;

import java.nio.file.Path;
import java.sql.DriverManager;
import java.time.*;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

/** Executes the unchanged story through production services, PostgreSQL and real commands. */
@Testcontainers
class SchoolStoryIntegrationTest {
    @Container static final PostgreSQLContainer<?> POSTGRES=new PostgreSQLContainer<>("postgres:17-alpine");
    private static final String WORLD="main-world";
    private static final Path STORY=Path.of("../Story/content-yaml");
    private final MutableClock clock=new MutableClock();
    private static final class MutableClock extends Clock {
        Instant now=Instant.parse("2026-01-01T00:00:00Z");
        public ZoneId getZone(){return ZoneOffset.UTC;}
        public Clock withZone(ZoneId zone){return this;}
        public Instant instant(){return now;}
        void advance(long seconds){now=now.plusSeconds(seconds);}
    }
    private ConfigurableApplicationContext boot(String schema,Path source) throws Exception {
        try(var connection=DriverManager.getConnection(POSTGRES.getJdbcUrl(),POSTGRES.getUsername(),POSTGRES.getPassword());var statement=connection.createStatement()) {
            statement.execute("CREATE SCHEMA IF NOT EXISTS "+schema); // Fixed test-owned identifiers only.
        }
        return new SpringApplicationBuilder(TextadventureApplication.class).web(WebApplicationType.NONE)
                .initializers(context -> context.getBeanFactory().registerSingleton("storyTestClock",clock))
                .run("--spring.datasource.url="+POSTGRES.getJdbcUrl()+"&currentSchema="+schema,
                        "--spring.datasource.username="+POSTGRES.getUsername(),"--spring.datasource.password="+POSTGRES.getPassword(),
                        "--spring.flyway.default-schema="+schema,"--game.timeline.initial-delay-ms=3600000",
                        "--app.world-content.path="+source.toAbsolutePath().normalize());
    }
    private static final class Game {
        final ConfigurableApplicationContext app; final PlayerIdentity player;
        Game(ConfigurableApplicationContext app,PlayerIdentity player){this.app=app;this.player=player;}
        GameCommandResult command(String text){return app.getBean(GameCommandService.class).submit(player,text);}
        GameCommandResult ok(String text){var result=command(text);assertThat(result.outcome()).as(text+": "+result.message()).isEqualTo(GameCommandResult.Outcome.OK);return result;}
        void rejects(String text,RejectionCode code){assertThat(command(text).code()).as(text).isEqualTo(code);}
        GameState state(){return app.getBean(TransactionTemplate.class).execute(s -> app.getBean(GameRuntime.class).load(app.getBean(PlayerStateRepository.class).findById(player.id()).orElseThrow()));}
        void goNpc(String key){go(state().world().npcTileKeys().get(key));}
        void go(String target) {
            var state=state();var engine=app.getBean(TransactionTemplate.class).execute(s -> app.getBean(GameRuntime.class).engineFor(WORLD));
            record Step(String tile,List<Direction> route) { }
            var queue=new ArrayDeque<Step>();var seen=new HashSet<String>();queue.add(new Step(state.player().tileKey(),List.of()));
            while(!queue.isEmpty()) {
                var step=queue.remove();if(!seen.add(step.tile()))continue;
                if(step.tile().equals(target)){for(var direction:step.route())ok("go "+direction.name().toLowerCase(Locale.ROOT));return;}
                for(var direction:Direction.values()) {
                    var result=engine.execute(new EngineRequest(state.withPlayer(state.player().withTileKey(step.tile())),new GameCommand.Move(direction)));
                    if(result instanceof EngineResult.Accepted accepted) {var route=new ArrayList<>(step.route());route.add(direction);queue.add(new Step(accepted.updatedState().player().tileKey(),route));}
                }
            }
            fail("No legal route from "+state.player().tileKey()+" to "+target);
        }
        Map<String,Integer> inventory(){return state().player().inventory();}
    }
    @Test void e0206E0406E0506E0703E0804E0905E1105CompletesAuthoredQuestAndRestoresEveryTransition() throws Exception {
        String token;
        try(var app=boot("story",STORY)) {
            var session=app.getBean(PlayerSessionService.class).create("Alice");token=session.token();
            app.getBean(GameStartService.class).start(session.player());var game=new Game(app,session.player());
            assertThat(game.state().player().tileKey()).isEqualTo("eg-hallway-29-20");
            game.go("main-hall-29-24");
            game.ok("pet cat");game.ok("pet cat");
            assertThat(game.state().player().story().counters()).containsEntry("cat",2);
        }
        try(var app=boot("story",STORY)) {
            var player=app.getBean(PlayerSessionService.class).authenticate(token).player();var game=new Game(app,player);
            assertThat(game.ok("pet cat").message()).contains("Cat");assertThat(game.state().player().story().counters()).containsEntry("cat",0);
            game.goNpc("teacher-wl");game.ok("talk to teacher-wl");
            assertThat(app.getBean(JdbcTemplate.class).queryForObject("SELECT count(*) FROM player_quest_progress WHERE player_id=?",Integer.class,player.id())).isZero();
            game.ok("answer 1 to teacher-wl");game.ok("answer 1 to teacher-wl");
            assertThat(((CommandDetails.ActiveQuests)game.ok("quests").details()).quests()).extracting(CommandDetails.Quest::title).containsExactly("Obtain Answer Key");
            game.goNpc("teacher-gu");game.ok("talk to teacher-gu");
            game.go("og-hallway-38-2");game.rejects("open wl-office-lock",RejectionCode.LOCKED);
            game.ok("look at wl-office-lock");game.ok("interact with wl-office-lock");
            game.goNpc("teacher-hu");game.ok("talk to teacher-hu");game.ok("answer 1 to teacher-hu");
            game.goNpc("staff-rosie");game.rejects("buy 2 musical-tickets from staff-rosie",RejectionCode.INSUFFICIENT_FUNDS);
            clock.advance(100);app.getBean(WorldTimelineService.class).refresh(WORLD);
            game.go("cafe-31-19");assertThat(game.state().world().itemsOn("cafe-31-19")).containsEntry("coin",24);
            game.ok("take 24 coins");game.goNpc("staff-rosie");
            game.ok("exchange 10 coins for DS with staff-rosie");game.ok("exchange 1 DS for LS with staff-rosie");
            game.ok("buy 2 musical-tickets from staff-rosie");assertThat(game.inventory()).containsEntry("musical-tickets",2).doesNotContainKeys("coin","dixi-sticker","lumbus-sticker");
            game.goNpc("teacher-lr");game.ok("talk to Mr. Loibner");game.ok("answer 1 to Mr. Loibner");game.ok("answer 1 to teacher-lr");
            game.ok("drop musical-tickets");game.rejects("answer 1 to teacher-lr",RejectionCode.NOT_CARRIED);
            assertThat(game.inventory()).doesNotContainKey("bunker-key");game.ok("take musical-tickets");game.ok("answer 1 to teacher-lr");
            assertThat(game.inventory()).containsEntry("bunker-key",1).doesNotContainKey("musical-tickets");
            game.ok("answer 1 to teacher-lr");game.ok("talk to teacher-lr");game.rejects("answer 2 to teacher-lr",RejectionCode.QUEST_NOT_READY);
            assertThat(game.inventory()).containsEntry("bunker-key",1);
            game.go("eg-u04-44-2");game.ok("open bunker-door");game.go("bunker-44-2");
            game.ok("take ladder-parts");game.ok("take broken-ladder");game.ok("combine broken-ladder with ladder-parts");
            game.go("l-wl-38-3");game.rejects("take answer-key",RejectionCode.NOT_HERE);
            game.ok("use repaired-ladder on top-shelf");assertThat(game.inventory()).containsEntry("answer-key",1);
            assertThat(game.command("use repaired-ladder on top-shelf").outcome()).isEqualTo(GameCommandResult.Outcome.REJECTED);
            game.goNpc("teacher-lr");game.ok("answer 2 to Mr. Loibner");assertThat(game.inventory()).doesNotContainKey("bunker-key");
            assertThat(app.getBean(JdbcTemplate.class).queryForObject("SELECT status FROM player_quest_progress WHERE player_id=? AND quest_key='steal-math-answer-key'",String.class,player.id())).isEqualTo("COMPLETED");
            assertThat(game.state().world().claimedObjects()).contains("top-shelf");
            game.go("eg-hallway-38-22");
            assertThat(game.ok("look").view().directions()).containsEntry(Direction.EAST, "WU");
            assertThat(game.ok("go east").view().location().name()).isEqualTo("WU");
        }
        try(var app=boot("story",STORY)) {
            var game=new Game(app,app.getBean(PlayerSessionService.class).authenticate(token).player());
            assertThat(game.inventory()).containsEntry("answer-key",1).doesNotContainKeys("bunker-key","broken-ladder","ladder-parts");
            assertThat(game.state().world().claimedObjects()).contains("top-shelf");
            assertThat(game.state().player().tileKey()).isEqualTo("wv-39-22");
            assertThat(game.ok("look").view().location().name()).isEqualTo("WU");
            clock.advance(5);app.getBean(WorldTimelineService.class).refresh(WORLD);app.getBean(WorldTimelineService.class).refresh(WORLD);
            assertThat(game.state().world().itemsOn("cafe-31-19")).containsEntry("coin",1);
        }
    }
    @Test void e1105E1205UpgradesThePublishedDemoWithoutLosingBackpacksQuestsOrClock() throws Exception {
        String token,backpack;Object anchor;
        try(var app=boot("upgrade",Path.of("src/test/resources/legacy-content"))) {
            var session=app.getBean(PlayerSessionService.class).create("Legacy");token=session.token();
            app.getBean(GameStartService.class).start(session.player());var game=new Game(app,session.player());
            game.ok("talk to teacher");game.ok("answer 1 to teacher");game.ok("go east");
            backpack=app.getBean(JdbcTemplate.class).queryForObject("SELECT snapshot::text FROM player_game_state WHERE player_id=?",String.class,session.player().id());
            anchor=app.getBean(GameClockStore.class).find(WORLD).orElseThrow();
        }
        clock.advance(1);
        for(int restart=0;restart<2;restart++)try(var app=boot("upgrade",STORY)) {
            var player=app.getBean(PlayerSessionService.class).authenticate(token).player();var game=new Game(app,player);
            assertThat(game.state().player().tileKey()).isEqualTo("main-hall-29-24");
            assertThat(game.inventory()).containsEntry("chalk",1);
            assertThat(app.getBean(JdbcTemplate.class).queryForObject("SELECT snapshot::text FROM player_game_state WHERE player_id=?",String.class,player.id())).isEqualTo(backpack);
            assertThat(app.getBean(GameClockStore.class).find(WORLD).orElseThrow()).isEqualTo(anchor);
            assertThat(app.getBean(JdbcTemplate.class).queryForObject("SELECT count(*) FROM story_compatibility_archive",Integer.class)).isEqualTo(1);
            assertThat(app.getBean(JdbcTemplate.class).queryForObject("SELECT status FROM player_quest_progress WHERE player_id=? AND quest_key='find-chalk'",String.class,player.id())).isEqualTo("ACTIVE");
        }
    }
}
