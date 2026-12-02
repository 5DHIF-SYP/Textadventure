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
            fields(v, "object", Set.of("key","name","description","objectType","movable","interactable","roomKey","tileKey","properties"));
            require(Boolean.FALSE.equals(v.get("movable")), "Only fixed objects are supported");
            var tile = optional(v,"tileKey"); checkRoom(v,"roomKey",tile,world);
            var properties = map(v.get("properties"), "object.properties");
            fields(properties,"object.properties",Set.of("lookText","asciiArtKey"));
            require(properties.get("asciiArtKey") == null, "ASCII asset references are not supported");
            return new ObjectDefinition(t(v,"key"),t(v,"name"),t(v,"description"),tile.orElseThrow(), optional(properties,"lookText"));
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
                var node = map(raw,"node"); fields(node,"node",Set.of("key","text","choices"));
                return new DialogDefinition.Node(t(node,"key"),t(node,"text"),list(node.get("choices"),"choices").stream().map(c -> {
                    var choice = map(c,"choice"); fields(choice,"choice",Set.of("text","nextNodeKey"));
                    return new DialogDefinition.Choice(t(choice,"text"),optional(choice,"nextNodeKey"));
                }).toList());
            }).toList());
        }).toList();
        var recipes = entries(path,"recipes").stream().map(v -> {
            fields(v,"recipe",Set.of("key","name","inputItemKeys","targetObjectKey","resultItemKey","consumeInputs","description"));
            var inputs = list(v.get("inputItemKeys"),"recipe.inputs").stream().map(raw -> {
                require(raw instanceof String && !((String)raw).isBlank(),"Recipe input must be text"); return (String)raw;
            }).toList();
            require(new HashSet<>(inputs).size() == inputs.size(),"Duplicate recipe input");
            require(v.get("consumeInputs") instanceof Boolean,"consumeInputs must be boolean");
            return new RecipeDefinition(t(v,"key"),t(v,"name"),Set.copyOf(inputs),optional(v,"targetObjectKey"),optional(v,"resultItemKey"),(Boolean)v.get("consumeInputs"));
        }).toList();
        var quests = entries(path,"quests").stream().map(v -> {
            fields(v,"quest",Set.of("key","name","description","assignedByNpcKey","objectives","rewards"));
            require(list(v.get("rewards"),"quest.rewards").isEmpty(),"Quest rewards must be empty; currencies are excluded (E18-02)");
            var objectives = list(v.get("objectives"),"quest.objectives").stream().map(raw -> {
                var o = map(raw,"objective"); fields(o,"objective",Set.of("key","description","objectiveType","targetKey","requiredAmount"));
                return new Objective(t(o,"key"),t(o,"description"),t(o,"objectiveType"),t(o,"targetKey"),integer(o.get("requiredAmount"),"objective amount"));
            }).toList();
            return new QuestDefinition(t(v,"key"),t(v,"name"),t(v,"assignedByNpcKey"),objectives);
        }).toList();
        var result = new GameplayDefinitions(items,objects,npcs,dialogs,recipes,quests);
        validate(result, world);
        return result;
    }

    public static GameContent content(GameplayDefinitions definitions, ImportedWorld world) {
        var map = new WorldMap(world.tiles().stream().map(t -> new Tile(t.tileKey(),t.description(),t.walkable(),false)).toList(),
                world.connections().stream().map(c -> new TileConnection(c.fromTileKey(),c.direction(),c.toTileKey())).toList());
        var builder = GameContent.builder(map,world.world().startTileKey());
        definitions.items().forEach(builder::item); definitions.objects().forEach(builder::object);
        definitions.npcs().forEach(builder::npc); definitions.dialogs().forEach(builder::dialog); definitions.recipes().forEach(builder::recipe);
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
                    case "HAVE_ITEM" -> d.items().stream().anyMatch(i -> i.key().equals(o.targetKey()));
                    case "INTERACT_WITH_NPC" -> d.npcs().stream().anyMatch(n -> n.key().equals(o.targetKey()));
                    case "ENTER_ROOM" -> world.rooms().stream().anyMatch(r -> r.roomKey().equals(o.targetKey()));
                    default -> false;
                };
                require(valid,"Quest references missing target " + o.targetKey());
            }
        }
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
