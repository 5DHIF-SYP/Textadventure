package at.htl.textadventure.domain;

import at.htl.textadventure.worlddefinition.GameplayDefinitions.QuestDefinition;
import java.util.*;

/** Ordered objective milestones, evaluated exclusively against accepted server state. */
public final class QuestProgressRules {
    private QuestProgressRules() { }
    public record Progress(String status, Set<String> completedObjectives) {
        public Progress {
            if (!Set.of("ACTIVE","COMPLETED").contains(status)) throw new IllegalArgumentException("Invalid quest status");
            completedObjectives=Set.copyOf(completedObjectives);
        }
    }
    public static Map<String,Progress> advance(List<QuestDefinition> quests, Map<String,Progress> previous,
            Map<String,Integer> inventory, String roomKey, Optional<String> talkedNpc) {
        var result=new TreeMap<>(previous);
        for(var q:quests) {
            var old=previous.get(q.key());
            if(old==null && !talkedNpc.filter(q.assignedByNpcKey()::equals).isPresent()) continue;
            if(old!=null && old.status().equals("COMPLETED")) continue;
            var completed=new TreeSet<String>(old==null ? Set.of() : old.completedObjectives());
            for(var objective:q.objectives()) {
                if(completed.contains(objective.key())) continue;
                boolean met=switch(objective.objectiveType()) {
                    case "HAVE_ITEM" -> inventory.getOrDefault(objective.targetKey(),0)>=objective.requiredAmount();
                    case "ENTER_ROOM" -> objective.targetKey().equals(roomKey);
                    case "INTERACT_WITH_NPC" -> talkedNpc.filter(objective.targetKey()::equals).isPresent();
                    default -> false;
                };
                if(!met) break;
                completed.add(objective.key());
            }
            result.put(q.key(),new Progress(completed.size()==q.objectives().size() ? "COMPLETED" : "ACTIVE",completed));
        }
        return Map.copyOf(result);
    }
}
