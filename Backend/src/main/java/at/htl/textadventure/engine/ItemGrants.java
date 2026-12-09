package at.htl.textadventure.engine;

import at.htl.textadventure.worlddefinition.GameContent;
import at.htl.textadventure.worlddefinition.GameplayDefinitions.ItemGrant;
import java.util.List;
import java.util.TreeMap;

/** Shared capacity/stack checks for dialogue, quest and event rewards. No partial grants. */
public final class ItemGrants {
    private ItemGrants() { }
    public static final class Rejected extends RuntimeException {
        private final EngineResult.Rejected rejection;
        public Rejected(RejectionCode code, String... args) { rejection = new EngineResult.Rejected(code, args); }
        public EngineResult.Rejected rejection() { return rejection; }
    }
    public static GameState apply(GameContent content, GameState state, List<ItemGrant> grants) {
        var inventory = new TreeMap<>(state.player().inventory());
        for (var grant : grants) {
            var item = content.item(grant.itemKey()).orElseThrow();
            long amount = (long)inventory.getOrDefault(item.key(),0) + grant.amount();
            if (amount > item.maxStack()) throw new Rejected(RejectionCode.STACK_FULL, item.name());
            inventory.put(item.key(), (int)amount);
            double weight = inventory.entrySet().stream().mapToDouble(e -> content.item(e.getKey()).orElseThrow().weight() * e.getValue()).sum();
            if (weight > content.carryCapacityKg() + 1e-9) throw new Rejected(RejectionCode.TOO_HEAVY, item.name());
        }
        return state.withPlayer(state.player().withInventory(inventory));
    }
}
