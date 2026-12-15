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
    private final at.htl.textadventure.config.StoryIntegrationProperties settings;
    public GameplayYamlLoader() { this(at.htl.textadventure.config.StoryIntegrationProperties.defaults()); }
    public GameplayYamlLoader(at.htl.textadventure.config.StoryIntegrationProperties settings) { this.settings=settings; }
    public GameplayDefinitions load(Path path, ImportedWorld world) {
        try { return parse(path,world); }
        catch(ContentValidationException invalid) { throw invalid; }
        catch(IllegalArgumentException | java.time.DateTimeException invalid) {
            throw new ContentValidationException("Invalid gameplay content in " + path + ": " + invalid.getMessage(),invalid);
        }
    }
    private GameplayDefinitions parse(Path path, ImportedWorld world) {
        var rawObjects=entries(path,"objects"); var rawNpcs=entries(path,"npcs"); var rawDialogs=entries(path,"dialogs"); var rawEvents=entries(path,"events"); var rawQuests=entries(path,"quests");
        var refs=new StoryReferenceResolver(world,rawObjects,rawNpcs);
        var items = entries(path, "items").stream().map(v -> {
            fields(v, "item", Set.of("key", "name", "description", "weight", "itemType", "stackable", "maxStack", "tags", "initialRoomKey", "initialTileKey"));
            boolean contained=rawObjects.stream().anyMatch(o -> o.get("properties") instanceof Map<?,?> props && v.get("key").equals(props.get("containsItemKey")));
            var tile = contained ? Optional.<String>empty() : refs.tile(optional(v,"initialTileKey"),v.get("initialRoomKey"));
            if(!contained) checkRoom(v,"initialRoomKey",tile,world);
            require(v.get("stackable") instanceof Boolean, "item.stackable must be boolean");
            int max = integer(v.get("maxStack"), "item.maxStack");
            require((Boolean)v.get("stackable") || max == 1, "Nonstackable item must have maxStack 1");
            require(v.get("weight") instanceof Number, "item.weight must be numeric");
            return new ItemDefinition(t(v,"key"), t(v,"name"), t(v,"description"), ((Number)v.get("weight")).doubleValue(), max, tile);
        }).toList();
        var objects = rawObjects.stream().map(v -> {
            fields(v, "object", Set.of("key","name","description","objectType","movable","interactable","allowedInteractions","roomKey","tileKey","properties"));
            require(Boolean.FALSE.equals(v.get("movable")), "Only fixed objects are supported");
            var tile = optional(v,"tileKey"); checkRoom(v,"roomKey",tile,world);
            var properties = map(v.get("properties"), "object.properties");
            fields(properties,"object.properties",Set.of("lookText","asciiArtKey","requiredItemKey","openedLookText","requiresItemKey","containsItemKey","spawnsItemKey","interaction","petsRequiredForHint","hints"));
            require(properties.get("asciiArtKey") == null, "ASCII asset references are not supported");
            require(v.get("interactable") instanceof Boolean, "object.interactable must be boolean");
            var interactions = v.containsKey("allowedInteractions") ? strings(v.get("allowedInteractions"),"object.allowedInteractions")
                    : Boolean.TRUE.equals(v.get("interactable")) ? Set.of("EXAMINE","USE") : Set.of("EXAMINE");
            require(Boolean.TRUE.equals(v.get("interactable")) || interactions.stream().allMatch("EXAMINE"::equals), "Noninteractable object cannot allow USE/OPEN");
            boolean legacy= !v.containsKey("allowedInteractions");
            boolean tamper=legacy && rawQuests.stream().flatMap(q -> list(q.get("objectives"),"objectives").stream()).map(o -> map(o,"objective"))
                    .anyMatch(o -> "INTERACT_OBJECT".equals(o.get("objectiveType")) && refs.object(t(o,"targetKey")).equals(t(v,"key")));
            boolean door=world.connections().stream().anyMatch(c -> c.doorKey().filter(t(v,"key")::equals).isPresent());
            var required=optional(properties,"requiredItemKey");
            var useRequired=Optional.<String>empty();
            if(properties.containsKey("requiresItemKey")) { if(door) required=optional(properties,"requiresItemKey"); else useRequired=optional(properties,"requiresItemKey"); }
            var verbs=new HashSet<>(interactions);
            if(legacy && (door || tamper)) { verbs.add("OPEN"); if(tamper) verbs.add("INTERACT"); }
            if(legacy && "PET".equals(properties.get("interaction"))) verbs.add("PET");
            var hints=properties.containsKey("hints") ? list(properties.get("hints"),"hints").stream().map(raw -> {
                var h=map(raw,"hint"); fields(h,"hint",Set.of("untilObjectiveKey","text","targetRoomKey"));
                return new ObjectBehavior.Hint(t(h,"untilObjectiveKey"),t(h,"text"),optional(h,"targetRoomKey"));
            }).toList() : List.<ObjectBehavior.Hint>of();
            var behavior=new ObjectBehavior(useRequired,optional(properties,"containsItemKey"),tamper,
                    properties.containsKey("petsRequiredForHint") ? integer(properties.get("petsRequiredForHint"),"petsRequiredForHint") : 0,hints);
            return new ObjectDefinition(t(v,"key"),t(v,"name"),t(v,"description"),tile.orElseThrow(), optional(properties,"lookText"),
                    verbs, required, optional(properties,"openedLookText"),behavior);
        }).toList();
        var npcs = rawNpcs.stream().map(v -> {
            fields(v,"npc",Set.of("key","name","description","initialRoomKey","initialTileKey","dialogKey","scheduleKey","tags"));
            var tile = optional(v,"initialTileKey"); checkRoom(v,"initialRoomKey",tile,world);
            optional(v,"scheduleKey"); // Routine definitions below own time-dependent locations.
            var dialog=optional(v,"dialogKey");
            if(dialog.isPresent() && rawDialogs.stream().noneMatch(d -> d.get("key").equals(v.get("dialogKey"))) && dialog.get().endsWith("-intro")) {
                var owned=rawDialogs.stream().filter(d -> refs.npc(t(d,"npcKey")).equals(t(v,"key"))).toList();
                require(owned.size()==1,"Missing/ambiguous NPC dialogue binding"); dialog=Optional.of(t(owned.getFirst(),"key"));
            }
            return new NpcDefinition(t(v,"key"),t(v,"name"),t(v,"description"),tile,dialog);
        }).toList();
        var dialogs = rawDialogs.stream().map(v -> {
            fields(v,"dialog",Set.of("key","npcKey","nodes"));
            String npcKey = refs.npc(t(v,"npcKey"));
            require(npcs.stream().anyMatch(n -> n.key().equals(npcKey) && n.dialogKey().orElse("").equals(t(v,"key"))), "Dialog NPC reference is inconsistent");
            return new DialogDefinition(t(v,"key"), list(v.get("nodes"),"dialog.nodes").stream().map(raw -> {
                var node = map(raw,"node"); fields(node,"node",Set.of("key","text","choices","giveItems"));
                return new DialogDefinition.Node(t(node,"key"),t(node,"text"),list(node.get("choices"),"choices").stream().map(c -> {
                    var choice = map(c,"choice"); fields(choice,"choice",Set.of("text","nextNodeKey","requires"));
                    var required=Optional.<String>empty();
                    if(choice.containsKey("requires")) { var condition=map(choice.get("requires"),"choice.requires"); fields(condition,"choice.requires",Set.of("hasItem")); required=optional(condition,"hasItem"); }
                    return new DialogDefinition.Choice(t(choice,"text"),optional(choice,"nextNodeKey"),required);
                }).toList(), grants(node.get("giveItems"), false));
            }).toList());
        }).toList();
        var recipes = entries(path,"recipes").stream().map(v -> {
            fields(v,"recipe",Set.of("key","name","inputItemKeys","targetObjectKey","resultItemKey","consumeInputs","description","opensTarget","inputQuantities","resultQuantity"));
            var inputs = list(v.get("inputItemKeys"),"recipe.inputs").stream().map(raw -> {
                require(raw instanceof String && !((String)raw).isBlank(),"Recipe input must be text"); return (String)raw;
            }).toList();
            require(new HashSet<>(inputs).size() == inputs.size(),"Duplicate recipe input");
            require(v.get("consumeInputs") instanceof Boolean,"consumeInputs must be boolean");
            require(!v.containsKey("opensTarget") || v.get("opensTarget") instanceof Boolean,"opensTarget must be boolean");
            var quantities=new TreeMap<String,Integer>(); if(v.containsKey("inputQuantities")) map(v.get("inputQuantities"),"inputQuantities").forEach((k,n) -> { require(k instanceof String,"Quantity key must be text"); quantities.put((String)k,integer(n,"input quantity")); });
            if(v.containsKey("resultQuantity")) require(integer(v.get("resultQuantity"),"result quantity")>0,"Recipe result quantity must be positive");
            return new RecipeDefinition(t(v,"key"),t(v,"name"),Set.copyOf(inputs),optional(v,"targetObjectKey"),optional(v,"resultItemKey"),(Boolean)v.get("consumeInputs"), Boolean.TRUE.equals(v.get("opensTarget")),quantities,v.containsKey("resultQuantity") ? integer(v.get("resultQuantity"),"result quantity") : 1);
        }).toList();
        var quests = rawQuests.stream().map(v -> {
            fields(v,"quest",Set.of("key","name","description","assignedByNpcKey","objectives","rewards"));
            var rewards = grants(v.get("rewards"), true);
            var objectives = list(v.get("objectives"),"quest.objectives").stream().map(raw -> {
                var o = map(raw,"objective"); fields(o,"objective",Set.of("key","description","objectiveType","targetKey","requiredAmount","recipientNpcKey","recipientKey"));
                String type=t(o,"objectiveType"); if(type.equals("GIVE_ITEM")) type="HAND_OVER_ITEM";
                String target=t(o,"targetKey");
                if(type.equals("INTERACT_OBJECT")) target=refs.object(target);
                if(type.equals("FIND_INFORMATION")) { try { target=refs.room(target); } catch(ContentValidationException missingRoom) { target=refs.npc(target); } }
                var recipient=optional(o,"recipientNpcKey").or(() -> optional(o,"recipientKey")).map(refs::npc);
                return new Objective(t(o,"key"),t(o,"description"),type,target,integer(o.get("requiredAmount"),"objective amount"),recipient);
            }).toList();
            boolean eventAssigned=!v.containsKey("assignedByNpcKey"); String assigner;
            if(eventAssigned) {
                var starts=rawEvents.stream().filter(e -> "DIALOG_NODE_REACHED".equals(e.get("triggerType")))
                        .filter(e -> list(e.get("actions"),"actions").stream().map(a -> map(a,"action"))
                                .anyMatch(a -> "START_QUEST".equals(a.get("type")) && v.get("key").equals(map(a.get("config"),"config").get("questKey")))).toList();
                require(starts.size()==1,"Quest without assignedByNpcKey needs one authored dialogue assignment event");
                String dialog=t(map(starts.getFirst().get("triggerConfig"),"triggerConfig"),"dialogKey");
                assigner=refs.npc(t(rawDialogs.stream().filter(d -> dialog.equals(d.get("key"))).findFirst().orElseThrow(),"npcKey"));
            } else assigner=refs.npc(t(v,"assignedByNpcKey"));
            return new QuestDefinition(t(v,"key"),t(v,"name"),assigner,objectives,rewards,eventAssigned);
        }).toList();
        var events = rawEvents.stream().map(v -> {
            fields(v,"event",Set.of("key","name","description","triggerType","triggerConfig","chancePercent","actions","oncePerSession"));
            String trigger = t(v,"triggerType");
            String field = switch(trigger) {
                case "ITEM_PICKED_UP" -> "itemKey";
                case "INTERACT_WITH_NPC" -> "npcKey";
                case "ENTER_ROOM" -> "roomKey";
                case "QUEST_COMPLETED" -> "questKey";
                case "OBJECT_OPENED" -> "objectKey";
                case "GAME_TIME" -> "atDateTime";
                case "DIALOG_NODE_REACHED" -> "dialogKey";
                default -> throw new ContentValidationException("events.yaml: unsupported trigger " + trigger);
            };
            var config = map(v.get("triggerConfig"),"event.triggerConfig"); fields(config,"event.triggerConfig",trigger.equals("DIALOG_NODE_REACHED") ? Set.of("dialogKey","nodeKey") : Set.of(field));
            require(v.get("chancePercent") instanceof Number,"Event chance must be numeric");
            require(v.get("oncePerSession") instanceof Boolean,"oncePerSession must be boolean");
            var actions = list(v.get("actions"),"event.actions").stream().map(raw -> {
                var action = map(raw,"event action"); fields(action,"event action",Set.of("type","config"));
                var c = map(action.get("config"),"event action.config"); String type = t(action,"type");
                return switch(type) {
                    case "SHOW_MESSAGE" -> { fields(c,"SHOW_MESSAGE",Set.of("text")); yield new EventAction(type,t(c,"text"),null,0,null); }
                    case "GIVE_ITEM", "TAKE_ITEM" -> { fields(c,type,Set.of("itemKey","amount")); yield new EventAction(type,null,t(c,"itemKey"),integer(c.get("amount"),"event amount"),null); }
                    case "START_QUEST" -> { fields(c,type,Set.of("questKey")); yield new EventAction(type,null,null,0,t(c,"questKey")); }
                    case "OPEN_OBJECT" -> { fields(c,"OPEN_OBJECT",Set.of("objectKey")); yield new EventAction(type,null,null,0,t(c,"objectKey")); }
                    case "SPAWN_ITEM" -> { fields(c,"SPAWN_ITEM",Set.of("itemKey","amount","tileKey")); yield new EventAction(type,null,t(c,"itemKey"),integer(c.get("amount"),"event amount"),null,t(c,"tileKey")); }
                    default -> throw new ContentValidationException("events.yaml: unsupported action " + type);
                };
            }).toList();
            return new EventDefinition(t(v,"key"),trigger,t(config,field),((Number)v.get("chancePercent")).doubleValue(),(Boolean)v.get("oncePerSession"),actions,trigger.equals("DIALOG_NODE_REACHED") ? t(config,"nodeKey") : null);
        }).toList();
        var result = new GameplayDefinitions(items,objects,npcs,dialogs,recipes,quests,events,schedules(path,world,npcs),economy(items,rawObjects,npcs));
        validate(result, world);
        return result;
    }

    public static GameContent content(GameplayDefinitions definitions, ImportedWorld world) {
        var roomNames=new HashMap<String,String>();world.rooms().forEach(r -> roomNames.put(r.roomKey(),r.name()));
        var map = new WorldMap(world.tiles().stream().map(t -> new Tile(t.tileKey(),Set.of("-","none").contains(t.description())?roomNames.get(t.roomKey()):t.description(),t.walkable(),false)).toList(),
                world.connections().stream().map(c -> new TileConnection(c.fromTileKey(),c.direction(),c.toTileKey())).toList());
        var builder = GameContent.builder(map,world.world().startTileKey());
        var tileRooms=new HashMap<String,String>();world.tiles().forEach(t -> tileRooms.put(t.tileKey(),t.roomKey()));
        world.rooms().forEach(r -> builder.roomName(r.roomKey(),r.name())); world.tiles().forEach(t -> builder.room(t.tileKey(),t.roomKey())); builder.economy(definitions.economy());
        definitions.items().forEach(builder::item); definitions.objects().forEach(builder::object);
        definitions.npcs().forEach(builder::npc); definitions.dialogs().forEach(builder::dialog); definitions.recipes().forEach(builder::recipe);
        definitions.quests().forEach(builder::quest);
        world.connections().forEach(c -> c.doorKey().ifPresent(key -> builder.door(c.fromTileKey(),c.direction(),key)));
        // Schema-1 quest locks are room access conditions even when old edges omit doorKey.
        for(var object:definitions.objects()) if(object.behavior().requiresTampering()) {
            String room=tileRooms.get(object.tileKey());
            for(var c:world.connections()) {
                String from=tileRooms.get(c.fromTileKey());
                String to=tileRooms.get(c.toTileKey());
                if(!from.equals(to) && (from.equals(room) || to.equals(room))) builder.door(c.fromTileKey(),c.direction(),object.key());
            }
        }
        return builder.build();
    }

    public static void validate(GameplayDefinitions d, ImportedWorld world) {
        content(d,world);
        world.entityRefs().forEach((group,refs) -> {
            String type=group.substring(group.indexOf('\n')+1);
            for(String ref:refs) {
                long matches=switch(type) {
                    case "objectKeys" -> d.objects().stream().filter(o -> o.key().equals(ref)).count();
                    case "npcKeys" -> d.npcs().stream().filter(n -> n.key().equals(ref) || n.key().equals("teacher-"+ref) || n.key().equals("staff-"+ref)).count();
                    case "eventKeys" -> d.events().stream().filter(e -> e.key().equals(ref)).count();
                    default -> 0;
                };
                require(matches==1,"rooms.yaml: missing/ambiguous entity reference "+ref);
            }
        });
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
                    case "FIND_INFORMATION" -> world.rooms().stream().anyMatch(r -> r.roomKey().equals(o.targetKey())) || d.npcs().stream().anyMatch(n -> n.key().equals(o.targetKey()));
                    case "INTERACT_OBJECT" -> d.objects().stream().anyMatch(obj -> obj.key().equals(o.targetKey()));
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
                case "DIALOG_NODE_REACHED" -> d.dialogs().stream().anyMatch(dialog -> dialog.key().equals(event.targetKey()) && dialog.node(event.nodeKey()).isPresent());
                case "GAME_TIME" -> true; // ISO timestamp was checked by the typed definition.
                default -> false;
            };
            require(valid,"events.yaml: missing trigger target " + event.targetKey());
            for (var action : event.actions()) {
                if (action.type().equals("GIVE_ITEM") || action.type().equals("TAKE_ITEM")) require(d.items().stream().anyMatch(i -> i.key().equals(action.itemKey()) && action.amount() <= i.maxStack()),"events.yaml: invalid item grant");
                if (action.type().equals("START_QUEST")) require(d.quests().stream().anyMatch(q -> q.key().equals(action.objectKey()) && q.eventAssigned()),"events.yaml: invalid explicit quest assignment");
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
                for(int day=0;day<7;day++) {
                    var date=java.time.LocalDate.of(2000,9,4).plusDays(day);
                    boolean overlap=b.days().contains(date.getDayOfWeek()) && a.contains(date.atTime(b.startTime()))
                            || a.days().contains(date.getDayOfWeek()) && b.contains(date.atTime(a.startTime()));
                    require(!overlap,"schedules.yaml: overlapping intervals");
                }
            }
        }
    }

    private List<DailySchedule> schedules(Path directory,ImportedWorld world,List<NpcDefinition> npcs) {
        var file=directory.resolve("schedules.yaml"); if (!Files.exists(file)) return List.of();
        var doc=new WorldYamlLoader().document(file,Set.of(1,2));
        boolean weekly=integer(doc.get("schemaVersion"),"schedules.schemaVersion")==1;
        fields(doc,"schedules.yaml",Set.of("schemaVersion","schedules"));
        return list(doc.get("schedules"),"schedules").stream().map(raw -> {
            var s=map(raw,"schedule"); fields(s,"schedule",Set.of("key","npcKey","entries"));
            var entries=list(s.get("entries"),"schedule.entries").stream().map(value -> {
                var e=map(value,"schedule entry"); fields(e,"schedule entry",weekly ? Set.of("startTime","endTime","roomKey","tileKey","dayOfWeek","activity") : Set.of("startTime","endTime","roomKey","tileKey"));
                var tile=optional(e,"tileKey");
                if(tile.isEmpty() && weekly) {
                    var home=npcs.stream().filter(n -> n.key().equals(t(s,"npcKey"))).findFirst().orElseThrow().initialTileKey().orElseThrow();
                    var origin=world.tiles().stream().filter(t -> t.tileKey().equals(home)).findFirst().orElseThrow();
                    String room=optional(e,"roomKey").orElse(origin.roomKey());
                    tile=world.tiles().stream().filter(t -> t.roomKey().equals(room) && t.walkable())
                            .min(Comparator.<at.htl.textadventure.persistence.TileDefinition>comparingLong(t -> Math.abs((long)t.x()-origin.x())+Math.abs((long)t.y()-origin.y())+1000*Math.abs((long)t.z()-origin.z())).thenComparing(t -> t.tileKey())).map(t -> t.tileKey());
                }
                checkRoom(e,"roomKey",tile,world);
                var days=weekly ? strings(e.get("dayOfWeek"),"dayOfWeek").stream().map(java.time.DayOfWeek::valueOf).collect(java.util.stream.Collectors.toSet()) : Set.of(java.time.DayOfWeek.values());
                try { return new ScheduleEntry(java.time.LocalTime.parse(t(e,"startTime")),java.time.LocalTime.parse(t(e,"endTime")),tile.orElseThrow(),days,optional(e,"activity").orElse("")); }
                catch(java.time.DateTimeException invalid) { throw new ContentValidationException("schedules.yaml: times must be quoted HH:mm strings",invalid); }
            }).toList();
            return new DailySchedule(t(s,"key"),t(s,"npcKey"),entries);
        }).toList();
    }
    private EconomyDefinition economy(List<ItemDefinition> items,List<Map<?,?>> objects,List<NpcDefinition> npcs) {
        var keys=items.stream().map(ItemDefinition::key).collect(java.util.stream.Collectors.toSet());
        if(!keys.containsAll(Set.of(settings.coinItem(),settings.baseItem(),settings.largeItem(),settings.saleItem()))) return EconomyDefinition.empty();
        require(npcs.stream().anyMatch(n -> n.key().equals(settings.shopNpc())),"Configured shop NPC is missing");
        var sources=objects.stream().filter(o -> settings.coinItem().equals(map(o.get("properties"),"properties").get("spawnsItemKey"))).toList();
        require(sources.size()==1,"Configured coin needs one authored spawnsItemKey source");
        String tile=t(sources.getFirst(),"tileKey");
        return new EconomyDefinition(settings.baseItem(),Map.of(settings.coinItem(),1,settings.baseItem(),1,settings.largeItem(),settings.largeValue()),
                List.of(new EconomyDefinition.Shop(settings.shopNpc(),settings.shopNpc(),settings.taxPercent(),Map.of(settings.saleItem(),settings.unitPrice()))),settings.coinIntervalSeconds(),settings.coinItem(),tile);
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
