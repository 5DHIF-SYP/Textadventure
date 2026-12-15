package at.htl.textadventure.worlddefinition;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** A predefined dialog from {@code Story/content-yaml/dialogs.yaml}. The first node is the start. */
public record DialogDefinition(String key, List<Node> nodes) {

    public DialogDefinition {
        Keys.require(key, "dialog key");
        Objects.requireNonNull(nodes, "dialog nodes must not be null");
        nodes = List.copyOf(nodes);
        if (nodes.isEmpty()) {
            throw new IllegalArgumentException("dialog needs at least one node: " + key);
        }
    }

    public Node start() {
        return nodes.getFirst();
    }

    public Optional<Node> node(String nodeKey) {
        return nodes.stream().filter(node -> node.key().equals(nodeKey)).findFirst();
    }

    public record Node(String key, String text, List<Choice> choices, List<GameplayDefinitions.ItemGrant> giveItems) {
        public Node(String key, String text, List<Choice> choices) { this(key, text, choices, List.of()); }

        public Node {
            Keys.require(key, "dialog node key");
            Keys.require(text, "dialog node text");
            Objects.requireNonNull(choices, "dialog choices must not be null");
            choices = List.copyOf(choices);
            giveItems = giveItems == null ? List.of() : List.copyOf(giveItems);
        }
    }

    /** @param nextNodeKey node that follows this answer; empty ends the conversation */
    public record Choice(String text, Optional<String> nextNodeKey, Optional<String> requiredItemKey) {
        public Choice(String text,Optional<String> next) { this(text,next,Optional.empty()); }

        public Choice {
            Keys.require(text, "dialog choice text");
            Keys.optional(nextNodeKey, "dialog choice nextNodeKey");
            requiredItemKey=requiredItemKey==null?Optional.empty():requiredItemKey;
        }
    }
}
