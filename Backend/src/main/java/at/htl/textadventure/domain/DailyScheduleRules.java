package at.htl.textadventure.domain;

import at.htl.textadventure.worlddefinition.GameplayDefinitions;
import java.time.LocalTime;
import java.util.Map;
import java.util.TreeMap;

/** Derivation from absolute authoritative time also handles downtime; no replay/reset is necessary. */
public final class DailyScheduleRules {
    private DailyScheduleRules() { }
    public static Map<String,String> locations(GameplayDefinitions definitions,Map<String,String> previous,LocalTime time) {
        return locations(definitions,previous,java.time.LocalDate.of(2000,9,4).atTime(time));
    }
    public static Map<String,String> locations(GameplayDefinitions definitions,Map<String,String> previous,java.time.LocalDateTime time) {
        var result=new TreeMap<>(previous);
        for (var schedule : definitions.schedules()) {
            var fallback=definitions.npcs().stream().filter(n -> n.key().equals(schedule.npcKey())).findFirst().orElseThrow().initialTileKey().orElseThrow();
            String tile=schedule.entries().stream().filter(e -> e.contains(time)).findFirst().map(GameplayDefinitions.ScheduleEntry::tileKey).orElse(fallback);
            result.put(schedule.npcKey(),tile);
        }
        return Map.copyOf(result);
    }
}
