package at.htl.textadventure.engine;

import at.htl.textadventure.worlddefinition.GameContent;
import at.htl.textadventure.worlddefinition.ItemDefinition;
import at.htl.textadventure.worlddefinition.NpcDefinition;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Runtime state of the shared world that every player sees (E10-03, E10-04).
 * If one player picks up the chalk, it is gone for everyone.
 *
 * @param itemsByTile      tile key to the items lying there (item key to amount)
 * @param npcTileKeys      NPC key to the tile the NPC is currently on
 * @param occupiedTileKeys explicit non-player collision obstacles (E02-04); never player positions.
 *                         The production runtime currently supplies an empty set.
 */
public record WorldState(Map<String, Map<String, Integer>> itemsByTile, Map<String, String> npcTileKeys,
                         Set<String> occupiedTileKeys, Set<String> openedObjects, Set<String> claimedObjects) {
    public WorldState(Map<String,Map<String,Integer>> items,Map<String,String> npcs,Set<String> occupied,Set<String> opened) { this(items,npcs,occupied,opened,Set.of()); }
    public WorldState(Map<String,Map<String,Integer>> items, Map<String,String> npcs, Set<String> occupied) {
        this(items, npcs, occupied, Set.of());
    }

    public WorldState {
        Objects.requireNonNull(itemsByTile, "itemsByTile must not be null");
        var tiles = new TreeMap<String, Map<String, Integer>>();
        itemsByTile.forEach((tile, items) -> {
            SortedMap<String, Integer> copy = PlayerState.amounts(items, "items on " + tile);
            if (!copy.isEmpty()) {
                tiles.put(tile, copy);
            }
        });
        itemsByTile = Collections.unmodifiableSortedMap(tiles);
        Objects.requireNonNull(npcTileKeys, "npcTileKeys must not be null");
        npcTileKeys = Collections.unmodifiableSortedMap(new TreeMap<>(npcTileKeys));
        Objects.requireNonNull(occupiedTileKeys, "occupiedTileKeys must not be null");
        occupiedTileKeys = Collections.unmodifiableSortedSet(new TreeSet<>(occupiedTileKeys));
        openedObjects = openedObjects == null ? Set.of() : Set.copyOf(openedObjects);
        claimedObjects=claimedObjects==null?Set.of():Set.copyOf(claimedObjects);
    }

    /**
     * The world as it is before anyone has played: items and NPCs on their initial tiles.
     * The backend stores this once when the world is created and never resets it on restart.
     */
    public static WorldState initial(GameContent content) {
        var items = new HashMap<String, Map<String, Integer>>();
        for (ItemDefinition item : content.items()) {
            item.initialTileKey().ifPresent(tile ->
                    items.computeIfAbsent(tile, key -> new HashMap<>()).merge(item.key(), 1, Integer::sum));
        }
        var npcs = new HashMap<String, String>();
        for (NpcDefinition npc : content.npcs()) {
            npc.initialTileKey().ifPresent(tile -> npcs.put(npc.key(), tile));
        }
        return new WorldState(items, npcs, Set.of());
    }

    public Map<String, Integer> itemsOn(String tileKey) {
        return itemsByTile.getOrDefault(tileKey, Map.of());
    }

    public SortedSet<String> npcsOn(String tileKey) {
        var npcs = new TreeSet<String>();
        npcTileKeys.forEach((npc, tile) -> {
            if (tile.equals(tileKey)) {
                npcs.add(npc);
            }
        });
        return Collections.unmodifiableSortedSet(npcs);
    }

    public WorldState withItemsOn(String tileKey, Map<String, Integer> items) {
        var tiles = new TreeMap<>(itemsByTile);
        tiles.put(tileKey, items);
        return new WorldState(tiles, npcTileKeys, occupiedTileKeys, openedObjects,claimedObjects);
    }
    public WorldState withOpenedObject(String key) {
        var opened = new TreeSet<>(openedObjects); opened.add(key);
        return new WorldState(itemsByTile, npcTileKeys, occupiedTileKeys, opened,claimedObjects);
    }
    public WorldState claim(String key) { var claimed=new TreeSet<>(claimedObjects);claimed.add(key);return new WorldState(itemsByTile,npcTileKeys,occupiedTileKeys,openedObjects,claimed); }
    public WorldState withNpcTiles(Map<String,String> npcs) {
        return new WorldState(itemsByTile, npcs, occupiedTileKeys, openedObjects,claimedObjects);
    }
}
