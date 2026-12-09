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






    @Test void e0204CollisionDoesNotOpenAKeyedPassage() {
        var state=new GameState(new PlayerState("hall",Map.of("key",1),Map.of()),new WorldState(Map.of(),Map.of(),Set.of("store")));
        assertThat(((EngineResult.Rejected)run(state,new GameCommand.Move(Direction.EAST))).code()).isEqualTo(RejectionCode.TILE_OCCUPIED);
        assertThat(state.world().openedObjects()).isEmpty();
    }
}
