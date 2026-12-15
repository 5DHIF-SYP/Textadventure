package at.htl.textadventure.application;

import at.htl.textadventure.application.game.GameView;
import at.htl.textadventure.command.GameCommand;
import at.htl.textadventure.engine.*;
import at.htl.textadventure.persistence.GameplayStore;
import at.htl.textadventure.realtime.AfterCommitNotificationPublisher;
import at.htl.textadventure.worlddefinition.GameplayDefinitions;
import at.htl.textadventure.worlddefinition.GameplayDefinitions.*;
import at.htl.textadventure.worlddefinition.importer.*;
import org.junit.jupiter.api.Test;
import java.nio.file.Path;
import java.util.*;
import java.util.random.RandomGenerator;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class GameplayProbabilityTest {
    @Test void e0702E0704SeedableBoundaryRollsPersistMissesAndNeverRerollOnceEvents() {
        var source=Path.of("src/test/resources/gameplay"); var world=new WorldYamlLoader().load(source);
        var base=new GameplayYamlLoader().load(source,world);
        var event=new EventDefinition("coin-flip","INTERACT_WITH_NPC","teacher",50,true,
                List.of(new EventAction("SHOW_MESSAGE","Rolled signal.",null,0,null),
                        new EventAction("GIVE_ITEM",null,"token",1,null),new EventAction("OPEN_OBJECT",null,null,0,"locker")));
        var defs=new GameplayDefinitions(base.items(),base.objects(),base.npcs(),base.dialogs(),base.recipes(),List.of(),List.of(event),List.of());
        var state=new GameState(PlayerState.startingAt("hall"),WorldState.initial(GameplayYamlLoader.content(defs,world)));
        var player=new at.htl.textadventure.persistence.PlayerState(UUID.randomUUID(),"mechanics-world","Alice","hall",0);
        var view=new GameView(new GameView.Location("Hall","Hall"),Map.of());
        for(double roll:List.of(49.999,50.0)) {
            var store=mock(GameplayStore.class); var random=mock(RandomGenerator.class);
            when(store.content(player.worldKey())).thenReturn(defs); when(store.map(player.worldKey())).thenReturn(world);
            when(store.quests(player.playerId())).thenReturn(Map.of()); when(store.events(player.playerId())).thenReturn(Map.of());
            when(random.nextDouble(100)).thenReturn(roll);
            var actions=new GameplayActions(store,mock(AfterCommitNotificationPublisher.class),random);
            var result=actions.accepted(player,new GameCommand.Talk("teacher"),state,state,List.of(),view);
            assertThat(result.messages().stream().anyMatch(m -> m.args().contains("Rolled signal."))).isEqualTo(roll<50);
            assertThat(result.state().player().inventory().containsKey("token")).isEqualTo(roll<50);
            assertThat(result.state().world().openedObjects().contains("locker")).isEqualTo(roll<50);
            var decision=new GameplayStore.EventProgress(1,roll<50 ? 1 : 0);
            verify(store).saveEvents(player.playerId(),Map.of(event.key(),decision));
            when(store.events(player.playerId())).thenReturn(Map.of(event.key(),decision));
            actions.accepted(player,new GameCommand.Talk("teacher"),state,state,List.of(),view);
            verify(random,times(1)).nextDouble(100);
        }
    }

    @Test void e0703ARejectedEventGrantCannotSavePartialActionsOrDecisions() {
        var source=Path.of("src/test/resources/gameplay"); var world=new WorldYamlLoader().load(source);
        var base=new GameplayYamlLoader().load(source,world);
        var event=new EventDefinition("heavy-gift","INTERACT_WITH_NPC","teacher",100,true,
                List.of(new EventAction("OPEN_OBJECT",null,null,0,"locker"),new EventAction("GIVE_ITEM",null,"heavy",1,null)));
        var defs=new GameplayDefinitions(base.items(),base.objects(),base.npcs(),base.dialogs(),base.recipes(),List.of(),List.of(event),List.of());
        var state=new GameState(PlayerState.startingAt("hall"),WorldState.initial(GameplayYamlLoader.content(defs,world)));
        var player=new at.htl.textadventure.persistence.PlayerState(UUID.randomUUID(),"mechanics-world","Alice","hall",0);
        var store=mock(GameplayStore.class); var publisher=mock(AfterCommitNotificationPublisher.class);
        when(store.content(player.worldKey())).thenReturn(defs); when(store.map(player.worldKey())).thenReturn(world);
        when(store.quests(player.playerId())).thenReturn(Map.of()); when(store.events(player.playerId())).thenReturn(Map.of());
        var actions=new GameplayActions(store,publisher);
        assertThatThrownBy(() -> actions.accepted(player,new GameCommand.Talk("teacher"),state,state,List.of(),
                new GameView(new GameView.Location("Hall","Hall"),Map.of()))).isInstanceOf(ItemGrants.Rejected.class);
        assertThat(state.world().openedObjects()).isEmpty();
        verify(store,never()).saveEvents(any(),any()); verify(store,never()).saveQuests(any(),any());
        verify(store,never()).clearMessages(any()); verifyNoInteractions(publisher);
    }
}
