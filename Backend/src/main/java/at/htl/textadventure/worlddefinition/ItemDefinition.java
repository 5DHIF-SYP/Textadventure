package at.htl.textadventure.worlddefinition;

import java.util.Optional;

/**
 * An item from {@code Story/content-yaml/items.yaml}.
 *
 * @param maxStack       how many of this item one player can carry; {@code stackable: false} in YAML means 1
 * @param initialTileKey tile the item lies on when the world is created, if any
 */
public record ItemDefinition(String key, String name, String description, double weight, int maxStack,
                             Optional<String> initialTileKey) {

    public ItemDefinition {
        Keys.require(key, "item key");
        Keys.require(name, "item name");
        Keys.require(description, "item description");
        if (weight < 0 || Double.isNaN(weight) || Double.isInfinite(weight)) {
            throw new IllegalArgumentException("item weight must be a non-negative number: " + key);
        }
        if (maxStack < 1) {
            throw new IllegalArgumentException("item maxStack must be at least 1: " + key);
        }
        Keys.optional(initialTileKey, "item initialTileKey");
    }
}
