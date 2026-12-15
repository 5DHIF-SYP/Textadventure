package at.htl.textadventure.worlddefinition;

import java.util.Optional;

/**
 * A fixed object in a room from {@code Story/content-yaml/objects.yaml}, e.g. a blackboard.
 * Objects cannot be picked up.
 *
 * @param lookText text for {@code look at}, from {@code properties.lookText}; falls back to the description
 */
public record ObjectDefinition(String key, String name, String description, String tileKey,
                               Optional<String> lookText, java.util.Set<String> allowedInteractions,
                               Optional<String> requiredItemKey, Optional<String> openedLookText, ObjectBehavior behavior) {
    public ObjectDefinition(String key,String name,String description,String tile,Optional<String> look,java.util.Set<String> interactions,Optional<String> required,Optional<String> opened) {
        this(key,name,description,tile,look,interactions,required,opened,ObjectBehavior.empty());
    }
    public ObjectDefinition(String key, String name, String description, String tile, Optional<String> lookText) {
        this(key, name, description, tile, lookText, java.util.Set.of("EXAMINE", "USE"), Optional.empty(), Optional.empty());
    }

    public ObjectDefinition {
        Keys.require(key, "object key");
        Keys.require(name, "object name");
        Keys.require(description, "object description");
        Keys.require(tileKey, "object tileKey");
        Keys.optional(lookText, "object lookText");
        allowedInteractions = allowedInteractions == null ? java.util.Set.of("EXAMINE", "USE") : java.util.Set.copyOf(allowedInteractions);
        if (!java.util.Set.of("EXAMINE", "USE", "OPEN", "PET", "INTERACT").containsAll(allowedInteractions))
            throw new IllegalArgumentException("Unsupported object interaction");
        requiredItemKey = requiredItemKey == null ? Optional.empty() : requiredItemKey;
        openedLookText = openedLookText == null ? Optional.empty() : openedLookText;
        Keys.optional(requiredItemKey, "object required item"); Keys.optional(openedLookText, "opened look text");
        if (requiredItemKey.isPresent() && !allowedInteractions.contains("OPEN"))
            throw new IllegalArgumentException("Locked object must support OPEN");
        behavior = behavior == null ? ObjectBehavior.empty() : behavior;
    }

    public String lookTextOrDescription() {
        return lookText.orElse(description);
    }
}
