package at.htl.textadventure.engine;

import java.util.List;
import java.util.Objects;

/**
 * Structured, read-only backpack contents for the frontend, which draws the ASCII frame with
 * the weight itself (E05-02, E05-04, E13-06).
 *
 * <p>Built by {@link GameEngine#inventory(GameState)} from the same weight calculation as the
 * text of the {@code inventory} command, so both always show the same numbers.
 *
 * @param items      carried items, sorted by key; keys without an item definition are left out
 * @param weightKg   total weight of everything carried
 * @param capacityKg carry limit of the player
 */
public record InventoryView(List<Entry> items, double weightKg, double capacityKg) {

    public InventoryView {
        items = List.copyOf(Objects.requireNonNull(items, "items must not be null"));
    }

    /**
     * One kind of item in the backpack.
     *
     * @param weightKg weight of a single piece, not of all {@code amount} pieces
     */
    public record Entry(String key, String name, int amount, double weightKg) {

        public Entry {
            Objects.requireNonNull(key, "key must not be null");
            Objects.requireNonNull(name, "name must not be null");
        }
    }
}
