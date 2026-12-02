package at.htl.textadventure.worlddefinition;

import java.util.Optional;

/**
 * A fixed object in a room from {@code Story/content-yaml/objects.yaml}, e.g. a blackboard.
 * Objects cannot be picked up.
 *
 * @param lookText text for {@code look at}, from {@code properties.lookText}; falls back to the description
 */
public record ObjectDefinition(String key, String name, String description, String tileKey,
                               Optional<String> lookText) {

    public ObjectDefinition {
        Keys.require(key, "object key");
        Keys.require(name, "object name");
        Keys.require(description, "object description");
        Keys.require(tileKey, "object tileKey");
        Keys.optional(lookText, "object lookText");
    }

    public String lookTextOrDescription() {
        return lookText.orElse(description);
    }
}
