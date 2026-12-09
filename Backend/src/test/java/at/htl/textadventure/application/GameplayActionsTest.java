package at.htl.textadventure.application;

import at.htl.textadventure.application.game.GameView;
import at.htl.textadventure.command.*;
import at.htl.textadventure.engine.*;
import at.htl.textadventure.persistence.GameplayStore;
import at.htl.textadventure.realtime.AfterCommitNotificationPublisher;
import at.htl.textadventure.worlddefinition.importer.*;
import org.junit.jupiter.api.Test;
import java.nio.file.Path;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class GameplayActionsTest {
    @Test void e0906E0806ReadCommandsDoNotSaveOrPublishAndTalkAssignsOnlyOwnQuest() {
        var source=Path.of("src/test/resources/legacy-content");
        var world=new WorldYamlLoader().load(source);
        var defs=new GameplayYamlLoader().load(source,world);
        var store=mock(GameplayStore.class); var publisher=mock(AfterCommitNotificationPublisher.class);
        var player=new at.htl.textadventure.persistence.PlayerState(UUID.randomUUID(),"main-world","Alice","main-hall-0-0",0);
        var state=new GameState(PlayerState.startingAt(player.currentTileKey()),WorldState.initial(GameplayYamlLoader.content(defs,world)));
        when(store.content("main-world")).thenReturn(defs); when(store.map("main-world")).thenReturn(world);
        when(store.quests(player.playerId())).thenReturn(Map.of()); when(store.audience("main-world")).thenReturn(Set.of(player.playerId()));
        var view=new GameView(new GameView.Location("Hall","Current tile"),Map.of(),new GameView.CalendarTime(2,"2000-09-02","00:01"));
        var actions=new GameplayActions(store,publisher);
        assertThat(actions.accepted(player,new GameCommand.Time(),state,state,List.of(),view).details())
                .isEqualTo(new CommandDetails.GameTimeResult(new CommandDetails.CalendarTime("2000-09-02","00:01")));
        assertThat(actions.accepted(player,new GameCommand.Quests(),state,state,List.of(),view).details())
                .isEqualTo(new CommandDetails.ActiveQuests(List.of()));
        verifyNoInteractions(publisher); verify(store,never()).saveQuests(any(),any());
        var assigned=actions.accepted(player,new GameCommand.Talk("teacher"),state,state,List.of(),view);
        assertThat(((CommandDetails.ActiveQuests)assigned.details()).quests()).hasSize(1);
        verify(store).saveQuests(eq(player.playerId()),argThat(progress -> progress.get("find-chalk").status().equals("ACTIVE")));
        verify(publisher).publishAfterCommit(Set.of(player.playerId()));
    }
    @Test void parsesTimeAndQuestAliasesAndHonorsOriginalLengthLimit() {
        var parser=new CommandParser();
        for(String text:List.of("time","show time","What time is it?")) assertThat(parser.parse(text).orElseThrow()).isInstanceOf(GameCommand.Time.class);
        for(String text:List.of("quests","show quests","Active quests!")) assertThat(parser.parse(text).orElseThrow()).isInstanceOf(GameCommand.Quests.class);
        assertThat(parser.parse(" ".repeat(1000)+"time")).isEmpty();
        assertThat(parser.parse("show quests for another player")).isEmpty();
    }
}
