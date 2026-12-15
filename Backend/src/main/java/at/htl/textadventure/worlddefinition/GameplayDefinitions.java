package at.htl.textadventure.worlddefinition;

import java.util.List;

/** Validated definition-owned snapshot, stored separately from runtime progress. */
public record GameplayDefinitions(List<ItemDefinition> items, List<ObjectDefinition> objects,
        List<NpcDefinition> npcs, List<DialogDefinition> dialogs, List<RecipeDefinition> recipes,
        List<QuestDefinition> quests, List<EventDefinition> events, List<DailySchedule> schedules, EconomyDefinition economy) {
    public GameplayDefinitions(List<ItemDefinition> items,List<ObjectDefinition> objects,List<NpcDefinition> npcs,List<DialogDefinition> dialogs,List<RecipeDefinition> recipes,List<QuestDefinition> quests,List<EventDefinition> events,List<DailySchedule> schedules) {
        this(items,objects,npcs,dialogs,recipes,quests,events,schedules,EconomyDefinition.empty());
    }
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
        economy = economy == null ? EconomyDefinition.empty() : economy;
    }
    public record QuestDefinition(String key, String name, String assignedByNpcKey, List<Objective> objectives,
                                  List<ItemGrant> rewards, boolean eventAssigned) {
        public QuestDefinition(String key,String name,String npc,List<Objective> objectives,List<ItemGrant> rewards) { this(key,name,npc,objectives,rewards,false); }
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
            if (!List.of("HAVE_ITEM", "HAND_OVER_ITEM", "INTERACT_WITH_NPC", "ENTER_ROOM", "FIND_INFORMATION", "INTERACT_OBJECT").contains(objectiveType) || requiredAmount < 1)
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
            if (!List.of("SHOW_MESSAGE", "GIVE_ITEM", "TAKE_ITEM", "START_QUEST", "OPEN_OBJECT", "SPAWN_ITEM").contains(type))
                throw new IllegalArgumentException("Unsupported event action");
            if (type.equals("SHOW_MESSAGE")) Keys.require(text, "event message");
            if (type.equals("GIVE_ITEM") || type.equals("SPAWN_ITEM") || type.equals("TAKE_ITEM")) {
                Keys.require(itemKey, "event item");
                if (amount < 1) throw new IllegalArgumentException("Event amount must be positive");
            }
            if (type.equals("OPEN_OBJECT")) Keys.require(objectKey, "event object");
            if (type.equals("SPAWN_ITEM")) Keys.require(tileKey, "spawn tile");
            if (type.equals("START_QUEST")) Keys.require(objectKey,"event quest");
        }
    }
    public record EventDefinition(String key, String triggerType, String targetKey, double chancePercent,
                                  boolean oncePerSession, List<EventAction> actions, String nodeKey) {
        public EventDefinition(String key,String type,String target,double chance,boolean once,List<EventAction> actions) { this(key,type,target,chance,once,actions,null); }
        public EventDefinition {
            Keys.require(key, "event key"); Keys.require(targetKey, "event target");
            if (!List.of("ITEM_PICKED_UP", "INTERACT_WITH_NPC", "ENTER_ROOM", "QUEST_COMPLETED", "OBJECT_OPENED", "GAME_TIME", "DIALOG_NODE_REACHED").contains(triggerType))
                throw new IllegalArgumentException("Unsupported event trigger");
            if (!Double.isFinite(chancePercent) || chancePercent < 0 || chancePercent > 100)
                throw new IllegalArgumentException("Event chance must be between 0 and 100");
            actions = List.copyOf(actions);
            if (actions.isEmpty()) throw new IllegalArgumentException("Event needs actions");
            if (triggerType.equals("DIALOG_NODE_REACHED")) Keys.require(nodeKey,"dialog event node");
            if (actions.stream().anyMatch(a -> a.type().equals("START_QUEST") || a.type().equals("TAKE_ITEM")) && !triggerType.equals("DIALOG_NODE_REACHED"))
                throw new IllegalArgumentException("Quest assignment/item handovers require an authored dialogue event");
            if (triggerType.equals("GAME_TIME")) {
                java.time.LocalDateTime.parse(targetKey);
                if (!oncePerSession || actions.stream().anyMatch(a -> a.type().equals("GIVE_ITEM")))
                    throw new IllegalArgumentException("GAME_TIME is world-once and cannot grant a personal inventory item; use SPAWN_ITEM");
            }
        }
    }
    /** Daily and explicitly approved weekday routines; absolute dated appointments remain deferred. */
    public record DailySchedule(String key, String npcKey, List<ScheduleEntry> entries) {
        public DailySchedule {
            Keys.require(key, "schedule key"); Keys.require(npcKey, "schedule NPC");
            entries = List.copyOf(entries);
            if (entries.isEmpty()) throw new IllegalArgumentException("Schedule needs entries");
        }
    }
    public record ScheduleEntry(java.time.LocalTime startTime, java.time.LocalTime endTime, String tileKey,
                                java.util.Set<java.time.DayOfWeek> days, String activity) {
        public ScheduleEntry(java.time.LocalTime start,java.time.LocalTime end,String tile) { this(start,end,tile,java.util.Set.of(java.time.DayOfWeek.values()),""); }
        public ScheduleEntry {
            java.util.Objects.requireNonNull(startTime); java.util.Objects.requireNonNull(endTime);
            Keys.require(tileKey, "schedule tile");
            if (startTime.equals(endTime)) throw new IllegalArgumentException("Schedule interval must not be empty");
            days = days == null ? java.util.Set.of(java.time.DayOfWeek.values()) : java.util.Set.copyOf(days);
            if(days.isEmpty()) throw new IllegalArgumentException("Schedule days must not be empty");
            activity = activity == null ? "" : activity;
        }
        public boolean contains(java.time.LocalTime time) {
            return startTime.isBefore(endTime) ? !time.isBefore(startTime) && time.isBefore(endTime)
                    : !time.isBefore(startTime) || time.isBefore(endTime);
        }
        public boolean contains(java.time.LocalDateTime time) {
            var day=time.toLocalDate();
            if(startTime.isAfter(endTime) && time.toLocalTime().isBefore(endTime)) day=day.minusDays(1);
            return days.contains(day.getDayOfWeek()) && contains(time.toLocalTime());
        }
    }
}
