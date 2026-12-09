package at.htl.textadventure.worlddefinition;

import java.util.List;

/** Validated definition-owned snapshot, stored separately from runtime progress. */
public record GameplayDefinitions(List<ItemDefinition> items, List<ObjectDefinition> objects,
        List<NpcDefinition> npcs, List<DialogDefinition> dialogs, List<RecipeDefinition> recipes,
        List<QuestDefinition> quests) {
    public GameplayDefinitions {
        items = List.copyOf(items); objects = List.copyOf(objects); npcs = List.copyOf(npcs);
        dialogs = List.copyOf(dialogs); recipes = List.copyOf(recipes); quests = List.copyOf(quests);
    }
    public record QuestDefinition(String key, String name, String assignedByNpcKey, List<Objective> objectives) {
        public QuestDefinition {
            Keys.require(key, "quest key"); Keys.require(name, "quest name");
            Keys.require(assignedByNpcKey, "quest assigning NPC");
            objectives = List.copyOf(objectives);
            if (objectives.isEmpty()) throw new IllegalArgumentException("Quest requires objectives");
        }
    }
    public record Objective(String key, String description, String objectiveType, String targetKey, int requiredAmount) {
        public Objective {
            Keys.require(key, "objective key"); Keys.require(description, "objective description");
            Keys.require(targetKey, "objective target");
            if (!List.of("HAVE_ITEM", "INTERACT_WITH_NPC", "ENTER_ROOM").contains(objectiveType) || requiredAmount < 1)
                throw new IllegalArgumentException("Unsupported quest objective or amount");
            if (!objectiveType.equals("HAVE_ITEM") && requiredAmount != 1)
                throw new IllegalArgumentException("Talk/enter objectives require amount 1");
        }
    }
}
