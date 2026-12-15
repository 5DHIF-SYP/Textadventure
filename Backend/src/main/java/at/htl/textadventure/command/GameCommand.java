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
        GameCommand.CombineItems, GameCommand.Talk, GameCommand.Choose, GameCommand.Give, GameCommand.Open,
        GameCommand.Help, GameCommand.Time, GameCommand.Quests, GameCommand.Interact, GameCommand.Buy, GameCommand.Exchange {

    record Interact(String target,String interaction) implements GameCommand {
        public Interact { requireText(target,"target"); if(!java.util.Set.of("PET","INTERACT").contains(interaction)) throw new IllegalArgumentException("Invalid interaction"); }
    }
    record Buy(String item,String npc,int amount) implements GameCommand {
        public Buy { requireText(item,"item");requireText(npc,"npc");if(amount<1)throw new IllegalArgumentException("Amount must be positive"); }
    }
    record Exchange(String item,String target,String npc,int amount) implements GameCommand {
        public Exchange { requireText(item,"item");requireText(target,"target");requireText(npc,"npc");if(amount<1)throw new IllegalArgumentException("Amount must be positive"); }
    }
    record Open(String target) implements GameCommand {
        public Open { requireText(target, "target"); }
    }
    record Choose(String npc, int choice) implements GameCommand {
        public Choose {
            requireText(npc,"npc");
            if(choice<1) throw new IllegalArgumentException("Choice number must be positive");
        }
    }
    /** A delivery of the amount requested by the current quest objective, never an arbitrary gift. */
    record Give(String item, String npc) implements GameCommand {
        public Give { requireText(item, "item"); requireText(npc, "npc"); }
    }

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
    record PickUp(String item,int amount) implements GameCommand {
        public PickUp(String item) { this(item,1); }

        public PickUp {
            requireText(item, "item"); if(amount<1) throw new IllegalArgumentException("Amount must be positive");
        }
    }

    /** {@code DROP} in actions.yaml. */
    record Drop(String item) implements GameCommand {

        public Drop {
            requireText(item, "item");
        }
    }

    /** {@code INVENTORY} in actions.yaml: shows the backpack (E05-09). */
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

    /** {@code HELP} in actions.yaml: explains how to play (E13-11). */
    record Help() implements GameCommand {
    }

    private static void requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
    }
}
