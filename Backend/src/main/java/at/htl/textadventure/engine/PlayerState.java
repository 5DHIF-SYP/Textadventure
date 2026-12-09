package at.htl.textadventure.engine;

import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * Runtime state of one player (E11-01): position, backpack and dialog progress per NPC (E06-08).
 * Maps are copied and sorted by key, so output and equality do not depend on map order.
 *
 * @param inventory    item key to amount (amount at least 1)
 * @param dialogNodes  NPC key to the dialog node the player is at
 */
public record PlayerState(String tileKey, Map<String, Integer> inventory, Map<String, String> dialogNodes,
                          java.util.Set<String> receivedDialogGrants, Map<String,String> shownDialogNodes, StoryProgress story) {
    public PlayerState(String tile,Map<String,Integer> inventory,Map<String,String> nodes,java.util.Set<String> grants,Map<String,String> shown) { this(tile,inventory,nodes,grants,shown,StoryProgress.empty()); }
    public PlayerState(String tile,Map<String,Integer> inventory,Map<String,String> nodes,java.util.Set<String> grants) {
        this(tile,inventory,nodes,grants,Map.of());
    }
    public PlayerState(String tile, Map<String,Integer> inventory, Map<String,String> nodes) {
        this(tile, inventory, nodes, java.util.Set.of());
    }

    public PlayerState {
        if (tileKey == null || tileKey.isBlank()) {
            throw new IllegalArgumentException("tileKey must not be blank");
        }
        inventory = amounts(inventory, "inventory");
        Objects.requireNonNull(dialogNodes, "dialogNodes must not be null");
        dialogNodes = Collections.unmodifiableSortedMap(new TreeMap<>(dialogNodes));
        receivedDialogGrants = receivedDialogGrants == null ? java.util.Set.of() : java.util.Set.copyOf(receivedDialogGrants);
        shownDialogNodes = shownDialogNodes == null ? Map.of() : Map.copyOf(shownDialogNodes);
        story=story==null?StoryProgress.empty():story;
    }

    /** A new player with an empty backpack on the given tile (E02-06). */
    public static PlayerState startingAt(String tileKey) {
        return new PlayerState(tileKey, Map.of(), Map.of());
    }

    public PlayerState withTileKey(String newTileKey) {
        return new PlayerState(newTileKey, inventory, dialogNodes, receivedDialogGrants,shownDialogNodes,story);
    }

    public PlayerState withInventory(Map<String, Integer> newInventory) {
        return new PlayerState(tileKey, newInventory, dialogNodes, receivedDialogGrants,shownDialogNodes,story);
    }

    public PlayerState withDialogNode(String npcKey, String nodeKey) {
        var nodes = new TreeMap<>(dialogNodes);
        nodes.put(npcKey, nodeKey);
        return new PlayerState(tileKey, inventory, nodes, receivedDialogGrants,shownDialogNodes,story);
    }

    public PlayerState withReceivedGrant(String grantKey) {
        var grants = new java.util.TreeSet<>(receivedDialogGrants); grants.add(grantKey);
        return new PlayerState(tileKey, inventory, dialogNodes, grants,shownDialogNodes,story);
    }
    public PlayerState withShownDialog(String npc,String node) {
        var shown=new TreeMap<>(shownDialogNodes);
        if(node==null) shown.remove(npc); else shown.put(npc,node);
        return new PlayerState(tileKey,inventory,dialogNodes,receivedDialogGrants,shown,story);
    }

    public PlayerState withStory(StoryProgress value) { return new PlayerState(tileKey,inventory,dialogNodes,receivedDialogGrants,shownDialogNodes,value); }

    static SortedMap<String, Integer> amounts(Map<String, Integer> source, String name) {
        Objects.requireNonNull(source, name + " must not be null");
        var copy = new TreeMap<String, Integer>();
        source.forEach((key, amount) -> {
            if (key == null || key.isBlank() || amount == null || amount < 1) {
                throw new IllegalArgumentException(name + " needs keys and amounts of at least 1: " + key + "=" + amount);
            }
            copy.put(key, amount);
        });
        return Collections.unmodifiableSortedMap(copy);
    }
}
