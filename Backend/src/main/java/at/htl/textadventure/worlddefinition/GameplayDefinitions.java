package at.htl.textadventure.worlddefinition;

import java.util.List;

/** Validated definition-owned snapshot, stored separately from runtime progress. */
public record GameplayDefinitions(List<ItemDefinition> items, List<ObjectDefinition> objects,
        List<NpcDefinition> npcs, List<DialogDefinition> dialogs, List<RecipeDefinition> recipes,
        List<QuestDefinition> quests, List<EventDefinition> events, List<DailySchedule> schedules) {
    public GameplayDefinitions(List<ItemDefinition> items, List<ObjectDefinition> objects,
            List<NpcDefinition> npcs, List<DialogDefinition> dialogs, List<RecipeDefinition> recipes,
            List<QuestDefinition> quests) {
        this(items, objects, npcs, dialogs, recipes, quests, List.of(), List.of());
    }
    public GameplayDefinitions {
        items = List.copyOf(items); objects = List.copyOf(objects); npcs = List.copyOf(npcs);
        dialogs = List.copyOf(dialogs); recipes = List.copyOf(recipes); quests = List.copyOf(quests);
        events = events == null ? List.of() : List.copyOf(events);
        schedules = schedules == null ? List.of() : List.copyOf(schedules);
    }
    public record QuestDefinition(String key, String name, String assignedByNpcKey, List<Objective> objectives,
                                  List<ItemGrant> rewards) {
        public QuestDefinition(String key, String name, String npc, List<Objective> objectives) {
            this(key, name, npc, objectives, List.of());
        }
        public QuestDefinition {
            Keys.require(key, "quest key"); Keys.require(name, "quest name");
            Keys.require(assignedByNpcKey, "quest assigning NPC");
            objectives = List.copyOf(objectives);
            rewards = rewards == null ? List.of() : List.copyOf(rewards);
            if (objectives.isEmpty()) throw new IllegalArgumentException("Quest requires objectives");
        }
    }
    public record Objective(String key, String description, String objectiveType, String targetKey, int requiredAmount,
                            java.util.Optional<String> recipientNpcKey) {
        public Objective(String key,String description,String type,String target,int amount) {
            this(key,description,type,target,amount,java.util.Optional.empty());
        }
        public Objective {
            Keys.require(key, "objective key"); Keys.require(description, "objective description");
            Keys.require(targetKey, "objective target");
            recipientNpcKey = recipientNpcKey == null ? java.util.Optional.empty() : recipientNpcKey;
            Keys.optional(recipientNpcKey,"handover recipient");
            if (recipientNpcKey.isPresent() && !"HAND_OVER_ITEM".equals(objectiveType)) throw new IllegalArgumentException("Only handover objectives have recipients");
            if (!List.of("HAVE_ITEM", "HAND_OVER_ITEM", "INTERACT_WITH_NPC", "ENTER_ROOM").contains(objectiveType) || requiredAmount < 1)
                throw new IllegalArgumentException("Unsupported quest objective or amount");
            if (!List.of("HAVE_ITEM", "HAND_OVER_ITEM").contains(objectiveType) && requiredAmount != 1)
                throw new IllegalArgumentException("Talk/enter objectives require amount 1");
        }
    }
    public record ItemGrant(String itemKey, int amount) {
        public ItemGrant {
            Keys.require(itemKey, "grant item");
            if (amount < 1) throw new IllegalArgumentException("Item grant amount must be positive");
        }
    }
    /** Actions are an allowlist, not scripts. Only the backend executes them. */
    public record EventAction(String type, String text, String itemKey, int amount, String objectKey, String tileKey) {
        public EventAction(String type,String text,String itemKey,int amount,String objectKey) { this(type,text,itemKey,amount,objectKey,null); }
        public EventAction {
            if (!List.of("SHOW_MESSAGE", "GIVE_ITEM", "OPEN_OBJECT", "SPAWN_ITEM").contains(type))
                throw new IllegalArgumentException("Unsupported event action");
            if (type.equals("SHOW_MESSAGE")) Keys.require(text, "event message");
            if (type.equals("GIVE_ITEM") || type.equals("SPAWN_ITEM")) {
                Keys.require(itemKey, "event item");
                if (amount < 1) throw new IllegalArgumentException("Event amount must be positive");
            }
            if (type.equals("OPEN_OBJECT")) Keys.require(objectKey, "event object");
            if (type.equals("SPAWN_ITEM")) Keys.require(tileKey, "spawn tile");
        }
    }
    public record EventDefinition(String key, String triggerType, String targetKey, double chancePercent,
                                  boolean oncePerSession, List<EventAction> actions) {
        public EventDefinition {
            Keys.require(key, "event key"); Keys.require(targetKey, "event target");
            if (!List.of("ITEM_PICKED_UP", "INTERACT_WITH_NPC", "ENTER_ROOM", "QUEST_COMPLETED", "OBJECT_OPENED", "GAME_TIME").contains(triggerType))
                throw new IllegalArgumentException("Unsupported event trigger");
            if (!Double.isFinite(chancePercent) || chancePercent < 0 || chancePercent > 100)
                throw new IllegalArgumentException("Event chance must be between 0 and 100");
            actions = List.copyOf(actions);
            if (actions.isEmpty()) throw new IllegalArgumentException("Event needs actions");
            if (triggerType.equals("GAME_TIME")) {
                java.time.LocalDateTime.parse(targetKey);
                if (!oncePerSession || actions.stream().anyMatch(a -> a.type().equals("GIVE_ITEM")))
                    throw new IllegalArgumentException("GAME_TIME is world-once and cannot grant a personal inventory item; use SPAWN_ITEM");
            }
        }
    }
    /** Simple daily routines only. Weekday/date schedules remain E18-07. */
    public record DailySchedule(String key, String npcKey, List<ScheduleEntry> entries) {
        public DailySchedule {
            Keys.require(key, "schedule key"); Keys.require(npcKey, "schedule NPC");
            entries = List.copyOf(entries);
            if (entries.isEmpty()) throw new IllegalArgumentException("Schedule needs entries");
        }
    }
    public record ScheduleEntry(java.time.LocalTime startTime, java.time.LocalTime endTime, String tileKey) {
        public ScheduleEntry {
            java.util.Objects.requireNonNull(startTime); java.util.Objects.requireNonNull(endTime);
            Keys.require(tileKey, "schedule tile");
            if (startTime.equals(endTime)) throw new IllegalArgumentException("Schedule interval must not be empty");
        }
        public boolean contains(java.time.LocalTime time) {
            return startTime.isBefore(endTime) ? !time.isBefore(startTime) && time.isBefore(endTime)
                    : !time.isBefore(startTime) || time.isBefore(endTime);
        }
    }
}
