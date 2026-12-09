package at.htl.textadventure.worlddefinition;

import at.htl.textadventure.domain.Direction;
import at.htl.textadventure.domain.WorldMap;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * Validated definitions bound to one engine instance, separate from mutable gameplay snapshots.
 *
 * <p>{@link #builder(WorldMap, String)} checks every reference when building and reports all
 * problems at once, so broken content fails at startup instead of during play (E12-05, NFR-08).
 */
public final class GameContent {

    private final WorldMap world;
    private final String startTileKey;
    private final double carryCapacityKg;
    private final Map<String, ItemDefinition> items;
    private final Map<String, ObjectDefinition> objects;
    private final Map<String, NpcDefinition> npcs;
    private final Map<String, DialogDefinition> dialogs;
    private final List<RecipeDefinition> recipes;
    private final Map<LockedExit, String> locks;
    private final Map<LockedExit, String> doors;
    private final List<GameplayDefinitions.QuestDefinition> quests;
    private final Map<String,String> tileRooms;
    private final Map<String,String> roomNames;
    private final EconomyDefinition economy;

    private GameContent(Builder builder, Map<String, ItemDefinition> items, Map<String, ObjectDefinition> objects,
                        Map<String, NpcDefinition> npcs, Map<String, DialogDefinition> dialogs,
                        Map<LockedExit, String> locks) {
        this.world = builder.world;
        this.startTileKey = builder.startTileKey;
        this.carryCapacityKg = builder.carryCapacityKg;
        this.items = Map.copyOf(items);
        this.objects = Map.copyOf(objects);
        this.npcs = Map.copyOf(npcs);
        this.dialogs = Map.copyOf(dialogs);
        this.recipes = List.copyOf(builder.recipes);
        this.locks = Map.copyOf(locks);
        this.doors = Map.copyOf(builder.doors);
        this.quests = List.copyOf(builder.quests);
        this.tileRooms=Map.copyOf(builder.tileRooms);this.roomNames=Map.copyOf(builder.roomNames); this.economy=builder.economy;
    }

    public static Builder builder(WorldMap world, String startTileKey) {
        return new Builder(world, startTileKey);
    }

    public WorldMap world() {
        return world;
    }

    /** Tile new players start on ({@code startTileKey} in {@code world.yaml}, E02-06). */
    public String startTileKey() {
        return startTileKey;
    }

    /** Maximum weight a player can carry (E05-04). */
    public double carryCapacityKg() {
        return carryCapacityKg;
    }

    public Optional<ItemDefinition> item(String key) {
        return Optional.ofNullable(key == null ? null : items.get(key));
    }

    public Collection<ItemDefinition> items() {
        return items.values();
    }

    public Optional<ObjectDefinition> object(String key) {
        return Optional.ofNullable(key == null ? null : objects.get(key));
    }

    /** Objects on a tile, sorted by key so that output is always in the same order. */
    public List<ObjectDefinition> objectsOn(String tileKey) {
        return objects.values().stream()
                .filter(object -> object.tileKey().equals(tileKey))
                .sorted(Comparator.comparing(ObjectDefinition::key))
                .toList();
    }

    public Optional<NpcDefinition> npc(String key) {
        return Optional.ofNullable(key == null ? null : npcs.get(key));
    }

    public Collection<NpcDefinition> npcs() {
        return npcs.values();
    }

    public Optional<DialogDefinition> dialog(String key) {
        return Optional.ofNullable(key == null ? null : dialogs.get(key));
    }

    /** Finds the recipe whose inputs are exactly {@code inputItemKeys} and whose target matches. */
    @SuppressWarnings("OptionalUsedAsFieldOrParameterType")
    public Optional<RecipeDefinition> recipeFor(Set<String> inputItemKeys, Optional<String> targetObjectKey) {
        return recipes.stream()
                .filter(recipe -> recipe.inputItemKeys().equals(inputItemKeys))
                .filter(recipe -> recipe.targetObjectKey().equals(targetObjectKey))
                .findFirst();
    }

    /** Item needed to leave {@code tileKey} in {@code direction}, if that exit is locked. */
    public Optional<String> requiredItemFor(String tileKey, Direction direction) {
        return Optional.ofNullable(locks.get(new LockedExit(tileKey, direction)));
    }

    private record LockedExit(String tileKey, Direction direction) {
    }

    public Optional<ObjectDefinition> doorFor(String tile, Direction direction) {
        return object(doors.get(new LockedExit(tile, direction)));
    }
    public List<GameplayDefinitions.QuestDefinition> quests() { return quests; }
    public String roomFor(String tile) { return tileRooms.getOrDefault(tile,tile); }
    public String roomName(String key) { return roomNames.getOrDefault(key,key); }
    public EconomyDefinition economy() { return economy; }
    public List<ObjectDefinition> visibleObjectsOn(String tile) {
        var result = new LinkedHashMap<String,ObjectDefinition>();
        objectsOn(tile).forEach(o -> result.put(o.key(), o));
        for (Direction direction : Direction.values()) doorFor(tile, direction).ifPresent(o -> result.put(o.key(), o));
        return result.values().stream().sorted(Comparator.comparing(ObjectDefinition::key)).toList();
    }

    public static final class Builder {

        private final WorldMap world;
        private final String startTileKey;
        private double carryCapacityKg = 20;
        private final List<ItemDefinition> items = new ArrayList<>();
        private final List<ObjectDefinition> objects = new ArrayList<>();
        private final List<NpcDefinition> npcs = new ArrayList<>();
        private final List<DialogDefinition> dialogs = new ArrayList<>();
        private final List<RecipeDefinition> recipes = new ArrayList<>();
        private final List<ExitLock> locks = new ArrayList<>();
        private final Map<LockedExit,String> doors = new LinkedHashMap<>();
        private final List<GameplayDefinitions.QuestDefinition> quests = new ArrayList<>();
        private final Map<String,String> tileRooms=new LinkedHashMap<>();
        private final Map<String,String> roomNames=new LinkedHashMap<>();
        private EconomyDefinition economy=EconomyDefinition.empty();

        private Builder(WorldMap world, String startTileKey) {
            this.world = Objects.requireNonNull(world, "world must not be null");
            this.startTileKey = startTileKey;
        }

        public Builder carryCapacityKg(double kg) {
            this.carryCapacityKg = kg;
            return this;
        }

        public Builder item(ItemDefinition item) {
            items.add(Objects.requireNonNull(item));
            return this;
        }

        public Builder object(ObjectDefinition object) {
            objects.add(Objects.requireNonNull(object));
            return this;
        }

        public Builder npc(NpcDefinition npc) {
            npcs.add(Objects.requireNonNull(npc));
            return this;
        }

        public Builder dialog(DialogDefinition dialog) {
            dialogs.add(Objects.requireNonNull(dialog));
            return this;
        }

        public Builder recipe(RecipeDefinition recipe) {
            recipes.add(Objects.requireNonNull(recipe));
            return this;
        }

        public Builder lock(ExitLock lock) {
            locks.add(Objects.requireNonNull(lock));
            return this;
        }
        public Builder door(String from, Direction direction, String objectKey) {
            doors.put(new LockedExit(from, direction), objectKey); return this;
        }
        public Builder quest(GameplayDefinitions.QuestDefinition quest) { quests.add(quest); return this; }
        public Builder room(String tile,String room) { tileRooms.put(tile,room);return this; }
        public Builder roomName(String key,String name) { roomNames.put(key,name);return this; }
        public Builder economy(EconomyDefinition value) { economy=value;return this; }

        /** Validates all references and builds the content, or throws with a list of every problem. */
        public GameContent build() {
            List<String> errors = new ArrayList<>();

            if (startTileKey == null || world.tile(startTileKey).isEmpty()) {
                errors.add("start tile does not exist: " + startTileKey);
            }
            if (!(carryCapacityKg > 0)) {
                errors.add("carry capacity must be positive: " + carryCapacityKg);
            }

            Map<String, ItemDefinition> itemsByKey = byKey("item", items, ItemDefinition::key, errors);
            Map<String, ObjectDefinition> objectsByKey = byKey("object", objects, ObjectDefinition::key, errors);
            Map<String, NpcDefinition> npcsByKey = byKey("npc", npcs, NpcDefinition::key, errors);
            Map<String, DialogDefinition> dialogsByKey = byKey("dialog", dialogs, DialogDefinition::key, errors);
            byKey("recipe", recipes, RecipeDefinition::key, errors);

            for (ItemDefinition item : items) {
                item.initialTileKey().ifPresent(tile -> requireTile(tile, "item " + item.key(), errors));
            }
            for (ObjectDefinition object : objects) {
                requireTile(object.tileKey(), "object " + object.key(), errors);
                object.requiredItemKey().filter(key -> !itemsByKey.containsKey(key))
                        .ifPresent(key -> errors.add("object " + object.key() + " requires unknown item " + key));
                object.behavior().requiredUseItemKey().filter(key -> !itemsByKey.containsKey(key)).ifPresent(key -> errors.add("Unknown required use item "+key));
                object.behavior().containsItemKey().ifPresent(key -> {
                    var item=itemsByKey.get(key);
                    if(item==null || item.initialTileKey().isPresent()) errors.add("Contained item must exist without a ground spawn: "+key);
                });
                for(var hint:object.behavior().hints()) {
                    if(quests.stream().flatMap(q -> q.objectives().stream()).noneMatch(o -> o.key().equals(hint.objectiveKey()))) errors.add("Missing hint objective "+hint.objectiveKey());
                    if(hint.roomKey().isPresent() && !tileRooms.containsValue(hint.roomKey().get())) errors.add("Missing hint room");
                }
            }
            for (NpcDefinition npc : npcs) {
                npc.initialTileKey().ifPresent(tile -> requireTile(tile, "npc " + npc.key(), errors));
                npc.dialogKey().filter(dialog -> !dialogsByKey.containsKey(dialog))
                        .ifPresent(dialog -> errors.add("npc " + npc.key() + " uses unknown dialog " + dialog));
            }
            for (DialogDefinition dialog : dialogs) {
                List<String> nodeKeys = dialog.nodes().stream().map(DialogDefinition.Node::key).toList();
                if (Set.copyOf(nodeKeys).size() != nodeKeys.size()) {
                    errors.add("dialog " + dialog.key() + " has duplicate node keys");
                }
                for (DialogDefinition.Node node : dialog.nodes()) {
                    validateGrants(node.giveItems(), itemsByKey, "dialog " + dialog.key(), errors);
                    for (DialogDefinition.Choice choice : node.choices()) {
                        if(choice.requiredItemKey().isPresent() && !itemsByKey.containsKey(choice.requiredItemKey().get())) errors.add("Missing dialogue condition item");
                        choice.nextNodeKey().filter(next -> !nodeKeys.contains(next))
                                .ifPresent(next -> errors.add("dialog " + dialog.key() + " node " + node.key()
                                        + " points to unknown node " + next));
                    }
                }
            }
            for (RecipeDefinition recipe : recipes) {
                for(var input:recipe.inputItemKeys()) if(itemsByKey.containsKey(input) && recipe.inputQuantities().getOrDefault(input,1)>itemsByKey.get(input).maxStack()) errors.add("Recipe input amount exceeds stack");
                if(recipe.resultItemKey().isPresent() && itemsByKey.containsKey(recipe.resultItemKey().get()) && recipe.resultQuantity()>itemsByKey.get(recipe.resultItemKey().get()).maxStack()) errors.add("Recipe result exceeds stack");
                recipe.inputItemKeys().stream().filter(input -> !itemsByKey.containsKey(input)).sorted()
                        .forEach(input -> errors.add("recipe " + recipe.key() + " uses unknown item " + input));
                recipe.targetObjectKey().filter(target -> !objectsByKey.containsKey(target))
                        .ifPresent(target -> errors.add("recipe " + recipe.key() + " targets unknown object " + target));
                recipe.resultItemKey().filter(result -> !itemsByKey.containsKey(result))
                        .ifPresent(result -> errors.add("recipe " + recipe.key() + " creates unknown item " + result));
                if(recipe.opensTarget() && recipe.targetObjectKey().map(objectsByKey::get).map(o -> !o.allowedInteractions().contains("OPEN")).orElse(true))
                    errors.add("recipe " + recipe.key() + " must open an OPEN object");
            }
            var signatures = new java.util.HashSet<String>();
            for (RecipeDefinition recipe : recipes) {
                String signature = new java.util.TreeSet<>(recipe.inputItemKeys()) + ":" + recipe.targetObjectKey();
                if (!signatures.add(signature)) errors.add("ambiguous recipe inputs: " + recipe.key());
            }
            for (var door : doors.entrySet()) {
                if (world.destinationFrom(door.getKey().tileKey(), door.getKey().direction()).isEmpty())
                    errors.add("door needs an existing connection");
                var object = objectsByKey.get(door.getValue());
                if (object == null || !object.allowedInteractions().contains("OPEN")) errors.add("door must reference an OPEN object: " + door.getValue());
                if (object != null && !object.tileKey().equals(door.getKey().tileKey())
                        && !world.destinationFrom(door.getKey().tileKey(),door.getKey().direction()).filter(object.tileKey()::equals).isPresent())
                    errors.add("door object must be on one endpoint of its connection");
            }
            for (var quest : quests) validateGrants(quest.rewards(), itemsByKey, "quest " + quest.key(), errors);
            if(!economy.values().isEmpty()) {
                if(economy.values().getOrDefault(economy.baseItemKey(),0)!=1) errors.add("Economy base denomination must have value 1");
                economy.values().forEach((key,value) -> { if(value<1 || !itemsByKey.containsKey(key)) errors.add("Invalid currency denomination"); });
                for(var shop:economy.shops()) if(!npcsByKey.containsKey(shop.npcKey()) || !itemsByKey.keySet().containsAll(shop.unitPrices().keySet())) errors.add("Invalid shop references");
            }

            Map<LockedExit, String> locksByExit = new LinkedHashMap<>();
            for (ExitLock lock : locks) {
                requireTile(lock.fromTileKey(), "lock", errors);
                if (!itemsByKey.containsKey(lock.requiredItemKey())) {
                    errors.add("lock at " + lock.fromTileKey() + " " + lock.direction()
                            + " needs unknown item " + lock.requiredItemKey());
                }
                if (locksByExit.putIfAbsent(new LockedExit(lock.fromTileKey(), lock.direction()),
                        lock.requiredItemKey()) != null) {
                    errors.add("duplicate lock at " + lock.fromTileKey() + " " + lock.direction());
                }
            }

            if (!errors.isEmpty()) {
                throw new IllegalArgumentException("Invalid game content:\n- " + String.join("\n- ", errors));
            }
            return new GameContent(this, itemsByKey, objectsByKey, npcsByKey, dialogsByKey, locksByExit);
        }

        private void requireTile(String tileKey, String owner, List<String> errors) {
            if (world.tile(tileKey).isEmpty()) {
                errors.add(owner + " is placed on unknown tile " + tileKey);
            }
        }

        private static void validateGrants(List<GameplayDefinitions.ItemGrant> grants,
                Map<String,ItemDefinition> items, String owner, List<String> errors) {
            for (var grant : grants) {
                var item = items.get(grant.itemKey());
                if (item == null || grant.amount() > item.maxStack()) errors.add(owner + " has an invalid item grant: " + grant.itemKey());
            }
        }

        private static <T> Map<String, T> byKey(String type, List<T> definitions, Function<T, String> key,
                                                 List<String> errors) {
            Map<String, T> result = new LinkedHashMap<>();
            for (T definition : definitions) {
                if (result.putIfAbsent(key.apply(definition), definition) != null) {
                    errors.add("duplicate " + type + " key " + key.apply(definition));
                }
            }
            return result;
        }
    }
}
