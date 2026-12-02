package at.htl.textadventure.domain;

import at.htl.textadventure.worlddefinition.GameplayDefinitions.*;
import at.htl.textadventure.domain.QuestProgressRules.Progress;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

class QuestProgressRulesTest {
    private final QuestDefinition quest=new QuestDefinition("chalk","Find chalk","teacher",List.of(
            new Objective("find","Find chalk","HAVE_ITEM","chalk",1),
            new Objective("talk","Return to teacher","INTERACT_WITH_NPC","teacher",1)));
    @Test void e0903AssignsOnlyThroughTheCorrectNpcAndCompletesOrderedObjectives() {
        assertThat(QuestProgressRules.advance(List.of(quest),Map.of(),Map.of(),"hall",Optional.of("stranger"))).isEmpty();
        var assigned=QuestProgressRules.advance(List.of(quest),Map.of(),Map.of(),"hall",Optional.of("teacher"));
        assertThat(assigned.get("chalk")).isEqualTo(new Progress("ACTIVE",Set.of()));
        var found=QuestProgressRules.advance(List.of(quest),assigned,Map.of("chalk",1),"hall",Optional.empty());
        assertThat(found.get("chalk")).isEqualTo(new Progress("ACTIVE",Set.of("find")));
        var done=QuestProgressRules.advance(List.of(quest),found,Map.of("chalk",1),"hall",Optional.of("teacher"));
        assertThat(done.get("chalk")).isEqualTo(new Progress("COMPLETED",Set.of("find","talk")));
        assertThat(QuestProgressRules.advance(List.of(quest),done,Map.of(),"hall",Optional.of("teacher"))).isEqualTo(done);
        assertThat(assigned.get("chalk").completedObjectives()).isEmpty();
    }
    @Test void e0902SupportsRoomObjectivesAndEnforcesItemAmounts() {
        var q=new QuestDefinition("visit","Visit","teacher",List.of(new Objective("room","Visit office","ENTER_ROOM","office",1),
                new Objective("items","Collect two","HAVE_ITEM","chalk",2)));
        var first=QuestProgressRules.advance(List.of(q),Map.of(),Map.of("chalk",1),"office",Optional.of("teacher"));
        assertThat(first.get("visit")).isEqualTo(new Progress("ACTIVE",Set.of("room")));
        var second=QuestProgressRules.advance(List.of(q),first,Map.of("chalk",2),"hall",Optional.empty());
        assertThat(second.get("visit").status()).isEqualTo("COMPLETED");
    }
    @Test void rejectsUnsupportedObjectiveAndInvalidAmount() {
        assertThatThrownBy(() -> new Objective("x","x","UNKNOWN","x",1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Objective("x","x","HAVE_ITEM","x",0)).isInstanceOf(IllegalArgumentException.class);
    }
}
