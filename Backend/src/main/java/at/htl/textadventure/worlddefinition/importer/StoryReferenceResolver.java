package at.htl.textadventure.worlddefinition.importer;
import java.util.*;
import static at.htl.textadventure.worlddefinition.importer.WorldContentValidator.require;

/** Narrow schema-1 reference aliases, resolved only when the authored ownership is unambiguous. */
final class StoryReferenceResolver {
    private final ImportedWorld world;
    private final List<Map<?,?>> objects,npcs;
    StoryReferenceResolver(ImportedWorld world,List<Map<?,?>> objects,List<Map<?,?>> npcs) { this.world=world;this.objects=objects;this.npcs=npcs; }
    String npc(String key) {
        var matches=npcs.stream().map(n -> (String)n.get("key")).filter(k -> k.equals(key) || k.equals("teacher-"+key) || k.equals("staff-"+key)).toList();
        require(matches.size()==1,"NPC alias must identify exactly one NPC: "+key);return matches.getFirst();
    }
    String room(String key) {
        if(world.rooms().stream().anyMatch(r -> r.roomKey().equals(key))) return key;
        if(key.endsWith("-room")) {
            String item=key.substring(0,key.length()-5);
            var matches=objects.stream().filter(o -> o.get("properties") instanceof Map<?,?> p && item.equals(p.get("containsItemKey")))
                    .map(o -> (String)o.get("roomKey")).distinct().toList();
            require(matches.size()==1,"Room alias must identify one authored item container: "+key);return matches.getFirst();
        }
        throw new ContentValidationException("Missing room: "+key);
    }
    String object(String key) {
        if(objects.stream().anyMatch(o -> key.equals(o.get("key")))) return key;
        if(key.endsWith("-lock")) {
            String room=room(key.substring(0,key.length()-5));
            var matches=objects.stream().filter(o -> room.equals(o.get("roomKey")) && ((String)o.get("name")).toLowerCase(Locale.ROOT).contains("lock"))
                    .map(o -> (String)o.get("key")).toList();
            require(matches.size()==1,"Lock alias must identify one object: "+key);return matches.getFirst();
        }
        throw new ContentValidationException("Missing object: "+key);
    }
    Optional<String> tile(Optional<String> tile,Object room) {
        if(tile.isEmpty() || world.tiles().stream().anyMatch(t -> t.tileKey().equals(tile.get()))) return tile;
        require(room instanceof String && tile.get().equals(room+"-0-0"),"Missing authored tile: "+tile.get());
        String canonical=room((String)room);
        var matches=world.tiles().stream().filter(t -> t.roomKey().equals(canonical)).toList();
        require(matches.size()==1,"Legacy tile alias is ambiguous: "+tile.get());return Optional.of(matches.getFirst().tileKey());
    }
}
