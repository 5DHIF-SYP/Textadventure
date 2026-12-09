package at.htl.textadventure.domain;

import at.htl.textadventure.worlddefinition.GameplayDefinitions;
import at.htl.textadventure.worlddefinition.GameplayDefinitions.*;
import at.htl.textadventure.worlddefinition.NpcDefinition;
import org.junit.jupiter.api.Test;
import java.time.LocalTime;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

class DailyScheduleRulesTest {
    @Test void e0606E0804HalfOpenDailyIntervalsHandleOvernightAndRestoreFallbackAfterDowntime() {
        var schedule=new DailySchedule("daily","npc",List.of(new ScheduleEntry(LocalTime.of(22,0),LocalTime.of(2,0),"night"),
                new ScheduleEntry(LocalTime.of(8,0),LocalTime.of(12,0),"office")));
        var d=new GameplayDefinitions(List.of(),List.of(),List.of(new NpcDefinition("npc","NPC","Description",Optional.of("home"),Optional.empty())),List.of(),List.of(),List.of(),List.of(),List.of(schedule));
        for(var entry:Map.of("21:59","home","22:00","night","23:59","night","00:00","night","01:59","night","02:00","home","08:00","office","12:00","home").entrySet())
            assertThat(DailyScheduleRules.locations(d,Map.of("npc","stale","other","unchanged"),LocalTime.parse(entry.getKey())))
                    .containsEntry("npc",entry.getValue()).containsEntry("other","unchanged");
    }
}
