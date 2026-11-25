package at.htl.textadventure.worlddefinition;

import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * A combination rule from {@code Story/content-yaml/recipes.yaml} (E05-06 to E05-08).
 *
 * <p>Either two or more items are combined with each other, or items are used on a
 * {@code targetObjectKey}. The result item and consuming the inputs are both optional.
 */
public record RecipeDefinition(String key, String name, Set<String> inputItemKeys,
                               Optional<String> targetObjectKey, Optional<String> resultItemKey,
                               boolean consumeInputs) {

    public RecipeDefinition {
        Keys.require(key, "recipe key");
        Keys.require(name, "recipe name");
        Objects.requireNonNull(inputItemKeys, "recipe inputItemKeys must not be null");
        inputItemKeys = Set.copyOf(inputItemKeys);
        if (inputItemKeys.isEmpty()) {
            throw new IllegalArgumentException("recipe needs at least one input item: " + key);
        }
        Keys.optional(targetObjectKey, "recipe targetObjectKey");
        Keys.optional(resultItemKey, "recipe resultItemKey");
    }
}
