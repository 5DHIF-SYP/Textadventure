package at.htl.textadventure.engine;

import at.htl.textadventure.command.*;
import at.htl.textadventure.domain.*;
import at.htl.textadventure.worlddefinition.GameplayDefinitions;
import at.htl.textadventure.worlddefinition.importer.*;
import org.junit.jupiter.api.Test;
import java.nio.file.Path;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

class ExtendedGameplayTest {
    private final Path source=Path.of("src/test/resources/gameplay");
    private final ImportedWorld world=new WorldYamlLoader().load(source);
    private final GameplayDefinitions definitions=new GameplayYamlLoader().load(source,world);
    private final at.htl.textadventure.worlddefinition.GameContent content=GameplayYamlLoader.content(definitions,world);
    private final DefaultGameEngine engine=new DefaultGameEngine(content);
    private GameState start() { return new GameState(PlayerState.startingAt("hall"),WorldState.initial(content)); }
    private EngineResult run(GameState state,GameCommand command) { return engine.execute(new EngineRequest(state,command)); }
    private GameState accepted(EngineResult result) { return ((EngineResult.Accepted)result).updatedState(); }

    @Test void e0303E0305KeyOpensSharedDoorFromEitherSideWithoutLeakingDestination() {
        var state=start();
        assertThat(engine.view(state).orElseThrow().surroundings().stream().filter(s -> s.direction()==Direction.EAST).findFirst().orElseThrow().tile()).isEmpty();
        assertThat(((EngineResult.Rejected)run(state,new GameCommand.Open("door"))).code()).isEqualTo(RejectionCode.LOCKED);
        assertThat(((EngineResult.Rejected)run(state,new GameCommand.Move(Direction.EAST))).code()).isEqualTo(RejectionCode.LOCKED);
        var carrying=state.withPlayer(state.player().withInventory(Map.of("key",1)));
        var opened=accepted(run(carrying,new GameCommand.UseItem("key",Optional.of("office-door"))));
        assertThat(opened.world().openedObjects()).containsExactly("office-door");
        assertThat(opened.player().inventory()).containsEntry("key",1);
        var other=new GameState(PlayerState.startingAt("store"),opened.world());
        assertThat(accepted(run(other,new GameCommand.Move(Direction.WEST))).player().tileKey()).isEqualTo("hall");
        assertThat(run(other,new GameCommand.LookAt("office-door")).messages()).contains(EngineMessage.of("engine.look-at","Office Door","The door is open."));
        assertThat(state.world().openedObjects()).isEmpty();
    }

    @Test void e0406E0508AllowedInteractionsAndRecipesAreAtomicAndChangeObjects() {
        var state=start().withPlayer(new PlayerState("yard",Map.of("battery",1),Map.of()));
        assertThat(run(state,new GameCommand.Open("plaque"))).isInstanceOf(EngineResult.Rejected.class);
        assertThat(run(state,new GameCommand.UseItem("battery",Optional.of("plaque")))).isInstanceOf(EngineResult.Rejected.class);
        var powered=accepted(run(state,new GameCommand.UseItem("battery",Optional.of("locker"))));
        assertThat(powered.world().openedObjects()).contains("locker");
        assertThat(powered.player().inventory()).isEmpty();
        var repeated=powered.withPlayer(powered.player().withInventory(Map.of("battery",1)));
        assertThat(run(repeated,new GameCommand.UseItem("battery",Optional.of("locker")))).isInstanceOf(EngineResult.Rejected.class);
        assertThat(repeated.player().inventory()).containsEntry("battery",1);
    }

    @Test void e0603E0608DialogueGiftsArePerPlayerOnceAndCannotBeLostOnCapacityRejection() {
        var state=start();
        var first=accepted(run(state,new GameCommand.Talk("teacher")));
        assertThat(first.player().inventory()).containsEntry("key",1);
        assertThat(first.player().receivedDialogGrants()).containsExactly("7:teacher:start");
        var dropped=first.withPlayer(first.player().withInventory(Map.of()));
        assertThat(accepted(run(dropped,new GameCommand.Talk("teacher"))).player().inventory()).isEmpty();
        var full=state.withPlayer(state.player().withInventory(Map.of("key",1)));
        assertThat(((EngineResult.Rejected)run(full,new GameCommand.Talk("teacher"))).code()).isEqualTo(RejectionCode.STACK_FULL);
        assertThat(full.player().receivedDialogGrants()).isEmpty();
        assertThat(accepted(run(start(),new GameCommand.Talk("teacher"))).player().inventory()).containsEntry("key",1);
    }

    @Test void e0902HandoversRequireAssignedCurrentObjectiveEnoughItemsAndVisibleNpc() {
        var state=start().withPlayer(new PlayerState("hall",Map.of("chalk",1),Map.of()));
        var command=new GameCommand.Give("chalk","teacher");
        assertThat(run(state,command)).isInstanceOf(EngineResult.Rejected.class);
        var early=Map.of("return-chalk",new QuestProgressRules.Progress("ACTIVE",Set.of()));
        assertThat(engine.execute(new EngineRequest(state,command,early))).isInstanceOf(EngineResult.Rejected.class);
        var active=Map.of("return-chalk",new QuestProgressRules.Progress("ACTIVE",Set.of("find")));
        var next=accepted(engine.execute(new EngineRequest(state,command,active)));
        assertThat(next.player().inventory()).isEmpty();
        var absent=state.withPlayer(state.player().withTileKey("yard"));
        assertThat(((EngineResult.Rejected)engine.execute(new EngineRequest(absent,command,active))).code()).isEqualTo(RejectionCode.NOT_HERE);
        var delivery=QuestProgressRules.delivery(definitions.quests(),active,"chalk","teacher",state.player().inventory());
        assertThat(QuestProgressRules.advance(definitions.quests(),active,next.player().inventory(),"",Optional.empty(),delivery).get("return-chalk").status()).isEqualTo("COMPLETED");
        assertThat(QuestProgressRules.delivery(definitions.quests(),active,"chalk","teacher",Map.of())).isEmpty();
    }

    @Test void nfr06ParsesOnlyCompleteOpenAndGiveCommands() {
        var parser=new CommandParser();
        assertThat(parser.parse("Give the chalk to the teacher!")).contains(new GameCommand.Give("chalk","teacher"));
        assertThat(parser.parse("hand over chalk to teacher")).contains(new GameCommand.Give("chalk","teacher"));
        assertThat(parser.parse("open the office door")).contains(new GameCommand.Open("office door"));
        assertThat(parser.parse("answer 2 to the teacher")).contains(new GameCommand.Choose("teacher",2));
        assertThat(parser.parse("choose 1 with teacher")).contains(new GameCommand.Choose("teacher",1));
        for(var invalid:List.of("give chalk","give to teacher","give chalk to","open","open the"," ".repeat(1000)+"open door")) assertThat(parser.parse(invalid)).isEmpty();
        for(var invalid:List.of("answer 0 to teacher","answer -1 to teacher","answer 999999999999 to teacher","answer 1","answer one to teacher")) assertThat(parser.parse(invalid)).isEmpty();
    }

    @Test void e0602E0608OnlyAnOfferedAnswerCanBeSelectedAndLeavingResetsWithoutRepeatingGifts() {
        var state=start();
        assertThat(run(state,new GameCommand.Choose("teacher",1))).isInstanceOf(EngineResult.Rejected.class);
        var shown=accepted(run(state,new GameCommand.Talk("teacher")));
        assertThat(run(shown,new GameCommand.Choose("teacher",3))).isInstanceOf(EngineResult.Rejected.class);
        var absent=shown.withPlayer(shown.player().withTileKey("yard"));
        assertThat(((EngineResult.Rejected)run(absent,new GameCommand.Choose("teacher",1))).code()).isEqualTo(RejectionCode.NOT_HERE);
        var help=accepted(run(shown,new GameCommand.Choose("teacher",1)));
        assertThat(help.player().shownDialogNodes()).containsEntry("teacher","help");
        assertThat(run(help,new GameCommand.Choose("teacher",1))).isInstanceOf(EngineResult.Rejected.class);
        var left=accepted(run(shown,new GameCommand.Choose("teacher",2)));
        assertThat(left.player().shownDialogNodes()).doesNotContainKey("teacher");
        assertThat(accepted(run(left,new GameCommand.Talk("teacher"))).player().inventory()).containsEntry("key",1);
    }

    @Test void e0902DeliveryMayNameAnotherRecipientAndRequiresTheFullAuthoredAmount() {
        var objective=new GameplayDefinitions.Objective("deliver","Deliver batteries","HAND_OVER_ITEM","battery",2,Optional.of("janitor"));
        var quest=new GameplayDefinitions.QuestDefinition("batteries","Deliver batteries","teacher",List.of(objective));
        var previous=Map.of("batteries",new QuestProgressRules.Progress("ACTIVE",Set.of()));
        assertThat(QuestProgressRules.delivery(List.of(quest),previous,"battery","teacher",Map.of("battery",2))).isEmpty();
        assertThat(QuestProgressRules.delivery(List.of(quest),previous,"battery","janitor",Map.of("battery",1))).isEmpty();
        var delivery=QuestProgressRules.delivery(List.of(quest),previous,"battery","janitor",Map.of("battery",2));
        assertThat(delivery.orElseThrow().amount()).isEqualTo(2);
        assertThat(QuestProgressRules.advance(List.of(quest),previous,Map.of(),"",Optional.empty(),delivery).get("batteries").status()).isEqualTo("COMPLETED");
    }

    @Test void e0204CollisionDoesNotOpenAKeyedPassage() {
        var state=new GameState(new PlayerState("hall",Map.of("key",1),Map.of()),new WorldState(Map.of(),Map.of(),Set.of("store")));
        assertThat(((EngineResult.Rejected)run(state,new GameCommand.Move(Direction.EAST))).code()).isEqualTo(RejectionCode.TILE_OCCUPIED);
        assertThat(state.world().openedObjects()).isEmpty();
    }
}
