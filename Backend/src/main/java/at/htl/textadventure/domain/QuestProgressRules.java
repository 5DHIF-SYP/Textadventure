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
        return advance(quests, previous, inventory, roomKey, talkedNpc, Optional.empty());
    }
    public record Delivery(String questKey, String objectiveKey, String itemKey, String npcKey, int amount) { }
    public record Evidence(Map<String,Integer> inventory,String roomKey,Optional<String> talkedNpc,Optional<Delivery> handedOver,
                           Set<String> facts,Set<String> interactions,Set<String> started) { }

    /** One delivery satisfies one current objective of one already assigned quest. */
    public static Optional<Delivery> delivery(List<QuestDefinition> quests, Map<String,Progress> previous,
            String itemKey, String npcKey, Map<String,Integer> inventory) {
        for (var quest : quests) {
            var progress = previous.get(quest.key());
            if (progress == null || !progress.status().equals("ACTIVE")) continue;
            var current = quest.objectives().stream().filter(o -> !progress.completedObjectives().contains(o.key())).findFirst();
            if (current.isPresent() && current.get().objectiveType().equals("HAND_OVER_ITEM")
                    && current.get().recipientNpcKey().orElse(quest.assignedByNpcKey()).equals(npcKey)
                    && current.get().targetKey().equals(itemKey) && inventory.getOrDefault(itemKey,0) >= current.get().requiredAmount()) {
                var objective = current.get();
                return Optional.of(new Delivery(quest.key(), objective.key(), itemKey, npcKey, objective.requiredAmount()));
            }
        }
        return Optional.empty();
    }
    public static Map<String,Progress> advance(List<QuestDefinition> quests, Map<String,Progress> previous,
            Map<String,Integer> inventory, String roomKey, Optional<String> talkedNpc, Optional<Delivery> handedOver) {
        return advance(quests,previous,new Evidence(inventory,roomKey,talkedNpc,handedOver,Set.of(),Set.of(),Set.of()));
    }
    public static Map<String,Progress> advance(List<QuestDefinition> quests,Map<String,Progress> previous,Evidence evidence) {
        var inventory=evidence.inventory(); var roomKey=evidence.roomKey(); var talkedNpc=evidence.talkedNpc(); var handedOver=evidence.handedOver();
        var result=new TreeMap<>(previous);
        for(var q:quests) {
            var old=previous.get(q.key());
            if(old==null && !evidence.started().contains(q.key()) && (q.eventAssigned() || !talkedNpc.filter(q.assignedByNpcKey()::equals).isPresent())) continue;
            if(old!=null && old.status().equals("COMPLETED")) continue;
            var completed=new TreeSet<String>(old==null ? Set.of() : old.completedObjectives());
            for(var objective:q.objectives()) {
                if(completed.contains(objective.key())) continue;
                boolean met=switch(objective.objectiveType()) {
                    case "HAVE_ITEM" -> inventory.getOrDefault(objective.targetKey(),0)>=objective.requiredAmount();
                    case "ENTER_ROOM" -> objective.targetKey().equals(roomKey);
                    case "INTERACT_WITH_NPC" -> talkedNpc.filter(objective.targetKey()::equals).isPresent();
                    case "HAND_OVER_ITEM" -> handedOver.filter(d -> d.questKey().equals(q.key()) && d.objectiveKey().equals(objective.key())).isPresent();
                    case "FIND_INFORMATION" -> evidence.facts().contains(objective.targetKey());
                    case "INTERACT_OBJECT" -> evidence.interactions().contains(objective.targetKey());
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
