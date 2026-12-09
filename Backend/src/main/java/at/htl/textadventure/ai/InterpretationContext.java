package at.htl.textadventure.ai;

import at.htl.textadventure.domain.Tile;
import at.htl.textadventure.engine.GameState;
import at.htl.textadventure.worlddefinition.GameContent;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * What the AI may know about the current situation: the {@code context} of actions.yaml.
 *
 * <p>Contains only what the player can see or carries right now, so the AI cannot learn hidden
 * information and cannot pick a key from somewhere else (NFR-06). Other players are not included.
 * Quest progress and other player identities are omitted; QUESTS is a backend query action.
 */
public record InterpretationContext(
        String tileKey,
        String tileDescription,
        List<Entity> visibleItems,
        List<Entity> visibleObjects,
        List<Entity> visibleNpcs,
        List<Entity> carriedItems,List<Entity> shopItems) {

    public InterpretationContext(String tile,String description,List<Entity> items,List<Entity> objects,List<Entity> npcs,List<Entity> carried) { this(tile,description,items,objects,npcs,carried,List.of()); }

    /** Something with a stable key and its display name. */
    public record Entity(String key, String name) {

        public Entity {
            Objects.requireNonNull(key, "key must not be null");
            Objects.requireNonNull(name, "name must not be null");
        }
    }

    public InterpretationContext {
        Objects.requireNonNull(tileKey, "tileKey must not be null");
        Objects.requireNonNull(tileDescription, "tileDescription must not be null");
        visibleItems = List.copyOf(visibleItems);
        visibleObjects = List.copyOf(visibleObjects);
        visibleNpcs = List.copyOf(visibleNpcs);
        carriedItems = List.copyOf(carriedItems);shopItems=List.copyOf(shopItems);
    }

    /** Reads the context from the state without changing it. Keys without a definition are left out. */
    public static InterpretationContext from(GameState state, GameContent content) {
        Objects.requireNonNull(state, "state must not be null");
        Objects.requireNonNull(content, "content must not be null");
        String tile = state.player().tileKey();
        String description = content.world().tile(tile).map(Tile::description).orElse("");

        List<Entity> items = sorted(state.world().itemsOn(tile).keySet().stream()
                .map(content::item).flatMap(Optional::stream)
                .map(item -> new Entity(item.key(), item.name())).toList());
        List<Entity> objects = sorted(content.visibleObjectsOn(tile).stream()
                .map(object -> new Entity(object.key(), object.name())).toList());
        List<Entity> npcs = sorted(state.world().npcsOn(tile).stream()
                .map(content::npc).flatMap(Optional::stream)
                .map(npc -> new Entity(npc.key(), npc.name())).toList());
        List<Entity> carried = sorted(state.player().inventory().keySet().stream()
                .map(content::item).flatMap(Optional::stream)
                .map(item -> new Entity(item.key(), item.name())).toList());
        var offered=content.economy().shops().stream().filter(s -> state.world().npcsOn(tile).contains(s.npcKey()))
                .flatMap(s -> java.util.stream.Stream.concat(s.unitPrices().keySet().stream(),content.economy().values().keySet().stream()))
                .distinct().map(content::item).flatMap(Optional::stream).map(i -> new Entity(i.key(),i.name())).toList();
        return new InterpretationContext(tile, description, items, objects, npcs, carried,sorted(offered));
    }

    /** True if the key is anything the player can see or carries. */
    public boolean isKnown(String key) {
        return contains(visibleItems, key) || contains(visibleObjects, key)
                || contains(visibleNpcs, key) || contains(carriedItems, key) || contains(shopItems,key);
    }

    private static boolean contains(List<Entity> entities, String key) {
        return entities.stream().anyMatch(entity -> entity.key().equals(key));
    }

    private static List<Entity> sorted(List<Entity> entities) {
        return entities.stream().sorted(Comparator.comparing(Entity::key)).toList();
    }
}
