package at.htl.textadventure.worlddefinition.importer;

import at.htl.textadventure.domain.*;
import at.htl.textadventure.worlddefinition.*;
import at.htl.textadventure.worlddefinition.GameplayDefinitions.*;
import java.nio.file.*;
import java.util.*;
import static at.htl.textadventure.worlddefinition.importer.WorldYamlLoader.*;
import static at.htl.textadventure.worlddefinition.importer.WorldContentValidator.require;

/** Optional v1 gameplay documents. Missing files mean no definitions, never a runtime reset. */
public class GameplayYamlLoader {
    public GameplayDefinitions load(Path path, ImportedWorld world) {
        try { return parse(path,world); }
        catch(ContentValidationException invalid) { throw invalid; }
        catch(IllegalArgumentException | java.time.DateTimeException invalid) {
            throw new ContentValidationException("Invalid gameplay content in " + path + ": " + invalid.getMessage(),invalid);
        }
    }
    private GameplayDefinitions parse(Path path, ImportedWorld world) {
        var items = entries(path, "items").stream().map(v -> {
            fields(v, "item", Set.of("key", "name", "description", "weight", "itemType", "stackable", "maxStack", "tags", "initialRoomKey", "initialTileKey"));
            var tile = optional(v, "initialTileKey"); checkRoom(v, "initialRoomKey", tile, world);
            require(v.get("stackable") instanceof Boolean, "item.stackable must be boolean");
            int max = integer(v.get("maxStack"), "item.maxStack");
            require((Boolean)v.get("stackable") || max == 1, "Nonstackable item must have maxStack 1");
            require(v.get("weight") instanceof Number, "item.weight must be numeric");
            return new ItemDefinition(t(v,"key"), t(v,"name"), t(v,"description"), ((Number)v.get("weight")).doubleValue(), max, tile);
        }).toList();
        var objects = entries(path, "objects").stream().map(v -> {
            fields(v, "object", Set.of("key","name","description","objectType","movable","interactable","allowedInteractions","roomKey","tileKey","properties"));
            require(Boolean.FALSE.equals(v.get("movable")), "Only fixed objects are supported");
            var tile = optional(v,"tileKey"); checkRoom(v,"roomKey",tile,world);
            var properties = map(v.get("properties"), "object.properties");
            fields(properties,"object.properties",Set.of("lookText","asciiArtKey","requiredItemKey","openedLookText"));
            require(properties.get("asciiArtKey") == null, "ASCII asset references are not supported");
            require(v.get("interactable") instanceof Boolean, "object.interactable must be boolean");
            var interactions = v.containsKey("allowedInteractions") ? strings(v.get("allowedInteractions"),"object.allowedInteractions")
                    : Boolean.TRUE.equals(v.get("interactable")) ? Set.of("EXAMINE","USE") : Set.of("EXAMINE");
            require(Boolean.TRUE.equals(v.get("interactable")) || interactions.stream().allMatch("EXAMINE"::equals), "Noninteractable object cannot allow USE/OPEN");
            return new ObjectDefinition(t(v,"key"),t(v,"name"),t(v,"description"),tile.orElseThrow(), optional(properties,"lookText"),
                    interactions, optional(properties,"requiredItemKey"), optional(properties,"openedLookText"));
        }).toList();
        var npcs = entries(path,"npcs").stream().map(v -> {
            fields(v,"npc",Set.of("key","name","description","initialRoomKey","initialTileKey","dialogKey","scheduleKey","tags"));
            var tile = optional(v,"initialTileKey"); checkRoom(v,"initialRoomKey",tile,world);
            optional(v,"scheduleKey"); // Metadata only; no scheduler is enabled.
            return new NpcDefinition(t(v,"key"),t(v,"name"),t(v,"description"),tile,optional(v,"dialogKey"));
        }).toList();
        var dialogs = entries(path,"dialogs").stream().map(v -> {
            fields(v,"dialog",Set.of("key","npcKey","nodes"));
            String npcKey = t(v,"npcKey");
            require(npcs.stream().anyMatch(n -> n.key().equals(npcKey) && n.dialogKey().orElse("").equals(t(v,"key"))), "Dialog NPC reference is inconsistent");
            return new DialogDefinition(t(v,"key"), list(v.get("nodes"),"dialog.nodes").stream().map(raw -> {
                var node = map(raw,"node"); fields(node,"node",Set.of("key","text","choices","giveItems"));
                return new DialogDefinition.Node(t(node,"key"),t(node,"text"),list(node.get("choices"),"choices").stream().map(c -> {
                    var choice = map(c,"choice"); fields(choice,"choice",Set.of("text","nextNodeKey"));
                    return new DialogDefinition.Choice(t(choice,"text"),optional(choice,"nextNodeKey"));
                }).toList(), grants(node.get("giveItems"), false));
            }).toList());
        }).toList();
        var recipes = entries(path,"recipes").stream().map(v -> {
            fields(v,"recipe",Set.of("key","name","inputItemKeys","targetObjectKey","resultItemKey","consumeInputs","description","opensTarget"));
            var inputs = list(v.get("inputItemKeys"),"recipe.inputs").stream().map(raw -> {
                require(raw instanceof String && !((String)raw).isBlank(),"Recipe input must be text"); return (String)raw;
            }).toList();
            require(new HashSet<>(inputs).size() == inputs.size(),"Duplicate recipe input");
            require(v.get("consumeInputs") instanceof Boolean,"consumeInputs must be boolean");
            require(!v.containsKey("opensTarget") || v.get("opensTarget") instanceof Boolean,"opensTarget must be boolean");
            return new RecipeDefinition(t(v,"key"),t(v,"name"),Set.copyOf(inputs),optional(v,"targetObjectKey"),optional(v,"resultItemKey"),(Boolean)v.get("consumeInputs"), Boolean.TRUE.equals(v.get("opensTarget")));
        }).toList();
        var quests = entries(path,"quests").stream().map(v -> {
            fields(v,"quest",Set.of("key","name","description","assignedByNpcKey","objectives","rewards"));
            var rewards = grants(v.get("rewards"), true);
            var objectives = list(v.get("objectives"),"quest.objectives").stream().map(raw -> {
                var o = map(raw,"objective"); fields(o,"objective",Set.of("key","description","objectiveType","targetKey","requiredAmount","recipientNpcKey"));
                return new Objective(t(o,"key"),t(o,"description"),t(o,"objectiveType"),t(o,"targetKey"),integer(o.get("requiredAmount"),"objective amount"),optional(o,"recipientNpcKey"));
            }).toList();
            return new QuestDefinition(t(v,"key"),t(v,"name"),t(v,"assignedByNpcKey"),objectives,rewards);
        }).toList();
        var events = entries(path,"events").stream().map(v -> {
            fields(v,"event",Set.of("key","name","description","triggerType","triggerConfig","chancePercent","actions","oncePerSession"));
            String trigger = t(v,"triggerType");
            String field = switch(trigger) {
                case "ITEM_PICKED_UP" -> "itemKey";
                case "INTERACT_WITH_NPC" -> "npcKey";
                case "ENTER_ROOM" -> "roomKey";
                case "QUEST_COMPLETED" -> "questKey";
                case "OBJECT_OPENED" -> "objectKey";
                case "GAME_TIME" -> "atDateTime";
                default -> throw new ContentValidationException("events.yaml: unsupported trigger " + trigger);
            };
            var config = map(v.get("triggerConfig"),"event.triggerConfig"); fields(config,"event.triggerConfig",Set.of(field));
            require(v.get("chancePercent") instanceof Number,"Event chance must be numeric");
            require(v.get("oncePerSession") instanceof Boolean,"oncePerSession must be boolean");
            var actions = list(v.get("actions"),"event.actions").stream().map(raw -> {
                var action = map(raw,"event action"); fields(action,"event action",Set.of("type","config"));
                var c = map(action.get("config"),"event action.config"); String type = t(action,"type");
                return switch(type) {
                    case "SHOW_MESSAGE" -> { fields(c,"SHOW_MESSAGE",Set.of("text")); yield new EventAction(type,t(c,"text"),null,0,null); }
                    case "GIVE_ITEM" -> { fields(c,"GIVE_ITEM",Set.of("itemKey","amount")); yield new EventAction(type,null,t(c,"itemKey"),integer(c.get("amount"),"event amount"),null); }
                    case "OPEN_OBJECT" -> { fields(c,"OPEN_OBJECT",Set.of("objectKey")); yield new EventAction(type,null,null,0,t(c,"objectKey")); }
                    case "SPAWN_ITEM" -> { fields(c,"SPAWN_ITEM",Set.of("itemKey","amount","tileKey")); yield new EventAction(type,null,t(c,"itemKey"),integer(c.get("amount"),"event amount"),null,t(c,"tileKey")); }
                    default -> throw new ContentValidationException("events.yaml: unsupported action " + type);
                };
            }).toList();
            return new EventDefinition(t(v,"key"),trigger,t(config,field),((Number)v.get("chancePercent")).doubleValue(),(Boolean)v.get("oncePerSession"),actions);
        }).toList();
        var result = new GameplayDefinitions(items,objects,npcs,dialogs,recipes,quests,events,schedules(path,world));
        validate(result, world);
        return result;
    }

    public static GameContent content(GameplayDefinitions definitions, ImportedWorld world) {
        var map = new WorldMap(world.tiles().stream().map(t -> new Tile(t.tileKey(),t.description(),t.walkable(),false)).toList(),
                world.connections().stream().map(c -> new TileConnection(c.fromTileKey(),c.direction(),c.toTileKey())).toList());
        var builder = GameContent.builder(map,world.world().startTileKey());
        definitions.items().forEach(builder::item); definitions.objects().forEach(builder::object);
        definitions.npcs().forEach(builder::npc); definitions.dialogs().forEach(builder::dialog); definitions.recipes().forEach(builder::recipe);
        definitions.quests().forEach(builder::quest);
        world.connections().forEach(c -> c.doorKey().ifPresent(key -> builder.door(c.fromTileKey(),c.direction(),key)));
        return builder.build();
    }

    public static void validate(GameplayDefinitions d, ImportedWorld world) {
        content(d,world);
        var keys = new HashSet<String>();
        for (var q : d.quests()) {
            require(keys.add(q.key()),"Duplicate quest key " + q.key());
            require(d.npcs().stream().anyMatch(n -> n.key().equals(q.assignedByNpcKey())),"Quest references missing NPC");
            var objectiveKeys = new HashSet<String>();
            for (var o : q.objectives()) {
                require(objectiveKeys.add(o.key()),"Duplicate objective key");
                boolean valid = switch(o.objectiveType()) {
                    case "HAVE_ITEM", "HAND_OVER_ITEM" -> d.items().stream().anyMatch(i -> i.key().equals(o.targetKey()) && o.requiredAmount() <= i.maxStack());
                    case "INTERACT_WITH_NPC" -> d.npcs().stream().anyMatch(n -> n.key().equals(o.targetKey()));
                    case "ENTER_ROOM" -> world.rooms().stream().anyMatch(r -> r.roomKey().equals(o.targetKey()));
                    default -> false;
                };
                require(valid,"Quest references missing target " + o.targetKey());
                require(o.recipientNpcKey().isEmpty() || d.npcs().stream().anyMatch(n -> n.key().equals(o.recipientNpcKey().orElseThrow())),"Quest references missing recipient NPC");
            }
        }
        keys.clear();
        for (var event : d.events()) {
            require(keys.add(event.key()),"events.yaml: duplicate event key " + event.key());
            boolean valid = switch(event.triggerType()) {
                case "ITEM_PICKED_UP" -> d.items().stream().anyMatch(i -> i.key().equals(event.targetKey()));
                case "INTERACT_WITH_NPC" -> d.npcs().stream().anyMatch(i -> i.key().equals(event.targetKey()));
                case "ENTER_ROOM" -> world.rooms().stream().anyMatch(i -> i.roomKey().equals(event.targetKey()));
                case "QUEST_COMPLETED" -> d.quests().stream().anyMatch(i -> i.key().equals(event.targetKey()));
                case "OBJECT_OPENED" -> d.objects().stream().anyMatch(i -> i.key().equals(event.targetKey()) && i.allowedInteractions().contains("OPEN"));
                case "GAME_TIME" -> true; // ISO timestamp was checked by the typed definition.
                default -> false;
            };
            require(valid,"events.yaml: missing trigger target " + event.targetKey());
            for (var action : event.actions()) {
                if (action.type().equals("GIVE_ITEM")) require(d.items().stream().anyMatch(i -> i.key().equals(action.itemKey()) && action.amount() <= i.maxStack()),"events.yaml: invalid item grant");
                if (action.type().equals("OPEN_OBJECT")) require(d.objects().stream().anyMatch(i -> i.key().equals(action.objectKey()) && i.allowedInteractions().contains("OPEN")),"events.yaml: invalid OPEN_OBJECT target");
                if (action.type().equals("SPAWN_ITEM")) {
                    require(d.items().stream().anyMatch(i -> i.key().equals(action.itemKey())),"events.yaml: missing spawned item");
                    require(world.tiles().stream().anyMatch(t -> t.tileKey().equals(action.tileKey()) && t.walkable()),"events.yaml: invalid spawn tile");
                }
            }
        }
        keys.clear(); var scheduledNpcs = new HashSet<String>();
        for (var schedule : d.schedules()) {
            require(keys.add(schedule.key()) && scheduledNpcs.add(schedule.npcKey()),"schedules.yaml: duplicate schedule key/NPC");
            require(d.npcs().stream().anyMatch(n -> n.key().equals(schedule.npcKey()) && n.initialTileKey().isPresent()),"schedules.yaml: missing NPC or fallback tile");
            String fallback=d.npcs().stream().filter(n -> n.key().equals(schedule.npcKey())).findFirst().orElseThrow().initialTileKey().orElseThrow();
            require(world.tiles().stream().anyMatch(t -> t.tileKey().equals(fallback) && t.walkable()),"schedules.yaml: fallback tile must be walkable");
            for (var entry : schedule.entries()) require(world.tiles().stream().anyMatch(t -> t.tileKey().equals(entry.tileKey()) && t.walkable()),"schedules.yaml: invalid destination tile");
            // End points are excluded. Testing each start catches overlap, including overnight intervals.
            for (int i=0;i<schedule.entries().size();i++) for (int j=i+1;j<schedule.entries().size();j++) {
                var a=schedule.entries().get(i); var b=schedule.entries().get(j);
                require(!a.contains(b.startTime()) && !b.contains(a.startTime()),"schedules.yaml: overlapping intervals");
            }
        }
    }

    private List<DailySchedule> schedules(Path directory,ImportedWorld world) {
        var file=directory.resolve("schedules.yaml"); if (!Files.exists(file)) return List.of();
        var doc=new WorldYamlLoader().document(file,Set.of(1,2));
        if (integer(doc.get("schemaVersion"),"schedules.schemaVersion")==1) {
            org.slf4j.LoggerFactory.getLogger(GameplayYamlLoader.class).info("Legacy schema-1 weekday schedules are inactive (E18-07); author schema-2 daily routines to enable scheduling");
            return List.of();
        }
        fields(doc,"schedules.yaml",Set.of("schemaVersion","schedules"));
        return list(doc.get("schedules"),"schedules").stream().map(raw -> {
            var s=map(raw,"schedule"); fields(s,"schedule",Set.of("key","npcKey","entries"));
            var entries=list(s.get("entries"),"schedule.entries").stream().map(value -> {
                var e=map(value,"schedule entry"); fields(e,"schedule entry",Set.of("startTime","endTime","roomKey","tileKey"));
                var tile=optional(e,"tileKey"); checkRoom(e,"roomKey",tile,world);
                try { return new ScheduleEntry(java.time.LocalTime.parse(t(e,"startTime")),java.time.LocalTime.parse(t(e,"endTime")),tile.orElseThrow()); }
                catch(java.time.DateTimeException invalid) { throw new ContentValidationException("schedules.yaml: times must be quoted HH:mm strings",invalid); }
            }).toList();
            return new DailySchedule(t(s,"key"),t(s,"npcKey"),entries);
        }).toList();
    }
    private static Set<String> strings(Object raw,String path) {
        var values=list(raw,path).stream().map(v -> { require(v instanceof String,path + " must contain strings"); return (String)v; }).toList();
        require(new HashSet<>(values).size()==values.size(),path + " contains duplicates"); return Set.copyOf(values);
    }
    private static List<ItemGrant> grants(Object raw,boolean rewards) {
        if (raw==null && !rewards) return List.of();
        return list(raw,rewards ? "quest.rewards" : "node.giveItems").stream().map(value -> {
            var g=map(value,"item grant");
            if (rewards) require("ITEM".equals(g.get("type")),"Only ITEM rewards are supported; currencies are excluded (E18-02)");
            fields(g,"item grant",rewards ? Set.of("type","itemKey","amount") : Set.of("itemKey","amount"));
            return new ItemGrant(t(g,"itemKey"),integer(g.get("amount"),"item grant amount"));
        }).toList();
    }
    private List<Map<?,?>> entries(Path path,String kind) {
        var file = path.resolve(kind + ".yaml");
        if (!Files.exists(file)) return List.of();
        var doc = new WorldYamlLoader().document(file,Set.of(1));
        fields(doc,file.toString(),Set.of("schemaVersion",kind));
        return list(doc.get(kind),kind).stream().<Map<?,?>>map(v -> map(v,kind)).toList();
    }
    private static String t(Map<?,?> v,String field) { return text(v,field,"gameplay",true); }
    private static Optional<String> optional(Map<?,?> v,String field) { return v.get(field)==null ? Optional.empty() : Optional.of(t(v,field)); }
    private static void checkRoom(Map<?,?> v,String field,Optional<String> tile,ImportedWorld world) {
        if (v.get(field)==null) return;
        require(tile.isPresent() && world.tiles().stream().anyMatch(t -> t.tileKey().equals(tile.get()) && t.roomKey().equals(v.get(field))),"Inconsistent room/tile reference");
    }
}
