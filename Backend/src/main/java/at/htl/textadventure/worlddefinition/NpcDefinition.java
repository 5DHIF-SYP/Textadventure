package at.htl.textadventure.worlddefinition;

import java.util.Optional;

/** An NPC from {@code Story/content-yaml/npcs.yaml}. Where the NPC currently stands is runtime state. */
public record NpcDefinition(String key, String name, String description, Optional<String> initialTileKey,
                            Optional<String> dialogKey) {

    public NpcDefinition {
        Keys.require(key, "npc key");
        Keys.require(name, "npc name");
        Keys.require(description, "npc description");
        Keys.optional(initialTileKey, "npc initialTileKey");
        Keys.optional(dialogKey, "npc dialogKey");
    }
}
