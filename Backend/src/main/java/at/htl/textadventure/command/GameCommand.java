package at.htl.textadventure.command;

import at.htl.textadventure.domain.Direction;

import java.util.Objects;
import java.util.Optional;

/**
 * Typed player actions. They mirror the action types in {@code Story/content-yaml/actions.yaml},
 * so the deterministic parser and a later AI interpreter produce the same commands (E01-02).
 *
 * <p>Targets such as {@code item} or {@code npc} hold either a stable key (from the AI) or the
 * player's own words (from the parser). The game engine resolves them against what the player
 * can actually see or carry.
 */
public sealed interface GameCommand permits GameCommand.Look, GameCommand.Move, GameCommand.LookAt,
        GameCommand.PickUp, GameCommand.Drop, GameCommand.Inventory, GameCommand.UseItem,
        GameCommand.CombineItems, GameCommand.Talk, GameCommand.Help, GameCommand.Time, GameCommand.Quests {

    record Time() implements GameCommand { }
    record Quests() implements GameCommand { }

    record Look() implements GameCommand {
    }

    record Move(Direction direction) implements GameCommand {
    }

    /** {@code LOOK_AT} in actions.yaml. */
    record LookAt(String target) implements GameCommand {

        public LookAt {
            requireText(target, "target");
        }
    }

    /** {@code PICK_UP} in actions.yaml. */
    record PickUp(String item) implements GameCommand {

        public PickUp {
            requireText(item, "item");
        }
    }

    /** {@code DROP} in actions.yaml. */
    record Drop(String item) implements GameCommand {

        public Drop {
            requireText(item, "item");
        }
    }

    /** Shows the backpack (E05-09). Not an AI action, only typed by the player. */
    record Inventory() implements GameCommand {
    }

    /** {@code USE_ITEM} in actions.yaml; {@code target} is optional. */
    record UseItem(String item, Optional<String> target) implements GameCommand {

        public UseItem {
            requireText(item, "item");
            Objects.requireNonNull(target, "target must not be null (use Optional.empty())");
            target.ifPresent(value -> requireText(value, "target"));
        }
    }

    /** {@code COMBINE_ITEMS} in actions.yaml; {@code second} can be an item or an object. */
    record CombineItems(String first, String second) implements GameCommand {

        public CombineItems {
            requireText(first, "first");
            requireText(second, "second");
        }
    }

    /** {@code TALK} in actions.yaml. */
    record Talk(String npc) implements GameCommand {

        public Talk {
            requireText(npc, "npc");
        }
    }

    /** Explains how to play (E13-11). Not an AI action, only typed by the player. */
    record Help() implements GameCommand {
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
    }
}
