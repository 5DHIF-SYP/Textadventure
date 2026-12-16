package at.htl.textadventure.engine;

import at.htl.textadventure.command.GameCommand;
import at.htl.textadventure.domain.Direction;
import at.htl.textadventure.domain.MovementResult;
import at.htl.textadventure.domain.MovementRules;
import at.htl.textadventure.domain.TileLookResult;
import at.htl.textadventure.domain.TileLookRules;
import at.htl.textadventure.engine.TargetResolver.Ambiguous;
import at.htl.textadventure.engine.TargetResolver.Candidate;
import at.htl.textadventure.engine.TargetResolver.Found;
import at.htl.textadventure.engine.TargetResolver.NotFound;
import at.htl.textadventure.engine.TargetResolver.Resolution;
import at.htl.textadventure.worlddefinition.DialogDefinition;
import at.htl.textadventure.worlddefinition.GameContent;
import at.htl.textadventure.worlddefinition.ItemDefinition;
import at.htl.textadventure.worlddefinition.NpcDefinition;
import at.htl.textadventure.worlddefinition.ObjectDefinition;
import at.htl.textadventure.worlddefinition.RecipeDefinition;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * Game rules for look, movement, items, combinations and talking (E02 to E06).
 *
 * <p>Static content is passed in once and kept in memory. Every call works only on the given
 * {@link GameState} and returns a new state instead of changing anything.
 */
public class DefaultGameEngine implements GameEngine {

    private static final double WEIGHT_TOLERANCE = 1e-9;

    private final GameContent content;
    private final MovementRules movementRules = new MovementRules();
    private final TileLookRules lookRules = new TileLookRules();

    public DefaultGameEngine(GameContent content) {
        this.content = Objects.requireNonNull(content, "content must not be null");
    }

    @Override
    public EngineResult execute(EngineRequest request) {
        Objects.requireNonNull(request, "request must not be null");
        GameState state = request.gameState();
        if (content.world().tile(state.player().tileKey()).isEmpty()) {
            return new EngineResult.Rejected(RejectionCode.WORLD_ERROR);
        }

        return switch (request.command()) {
            // Read-only application projections use the same validated state/view pipeline.
            case GameCommand.Time ignored -> accepted(state, EngineMessage.of("game.time.reply"));
            case GameCommand.Quests ignored -> accepted(state, EngineMessage.of("game.quests.reply"));
            case GameCommand.Look ignored -> look(state);
            case GameCommand.Move move -> move(state, move.direction());
            case GameCommand.LookAt lookAt -> lookAt(state, lookAt.target());
            case GameCommand.PickUp pickUp -> pickUp(state, pickUp.item(),pickUp.amount());
            case GameCommand.Drop drop -> drop(state, drop.item());
            case GameCommand.Inventory ignored -> inventoryCommand(state);
            case GameCommand.UseItem use -> use(state, use.item(), use.target());
            case GameCommand.CombineItems combine -> use(state, combine.first(), Optional.of(combine.second()));
            case GameCommand.Talk talk -> talk(state, talk.npc());
            case GameCommand.Choose choice -> choose(state,choice);
            case GameCommand.Interact interact -> interact(request,interact);
            case GameCommand.Buy buy -> shop(state,buy.npc(),buy.item(),Optional.empty(),buy.amount());
            case GameCommand.Exchange exchange -> shop(state,exchange.npc(),exchange.item(),Optional.of(exchange.target()),exchange.amount());
            case GameCommand.Open open -> open(state, open.target(), Optional.empty());
            case GameCommand.Give give -> give(request, give);
            case GameCommand.Help ignored -> accepted(state, EngineMessage.of(MessageKeys.HELP));
        };
    }

    @Override
    public Optional<TileLookResult> view(GameState gameState) {
        Objects.requireNonNull(gameState, "gameState must not be null");
        return lookRules.look(content.world(), gameState.player().tileKey()).map(view ->
                new TileLookResult(view.currentTile(), view.surroundings().stream().map(s -> {
                    boolean locked = content.requiredItemFor(gameState.player().tileKey(),s.direction())
                            .filter(key -> !gameState.player().inventory().containsKey(key)).isPresent();
                    var door = content.doorFor(gameState.player().tileKey(),s.direction());
                    boolean closed = door.filter(d -> !gameState.world().openedObjects().contains(d.key()))
                            .filter(d -> d.behavior().requiresTampering() || d.requiredItemKey().filter(key -> !gameState.player().inventory().containsKey(key)).isPresent()).isPresent();
                    return new at.htl.textadventure.domain.DirectionalTile(s.direction(),
                            locked || closed ? Optional.empty() : s.tile().filter(t -> t.walkable() && !t.blocked()));
                }).toList()));
    }

    @Override
    public InventoryView inventory(GameState gameState) {
        Objects.requireNonNull(gameState, "gameState must not be null");
        Map<String, Integer> inventory = gameState.player().inventory();
        List<InventoryView.Entry> entries = new ArrayList<>();
        new TreeMap<>(inventory).forEach((key, amount) -> content.item(key).ifPresent(item ->
                entries.add(new InventoryView.Entry(item.key(), item.name(), amount, item.weight()))));
        return new InventoryView(entries, weight(inventory), content.carryCapacityKg());
    }

    // ----------------------------------------------------------------- look and movement

    private EngineResult look(GameState state) {
        return accepted(state, EngineMessage.of(MessageKeys.LOOK), visibleThings(state, state.player().tileKey()));
    }

    private EngineResult move(GameState state, Direction direction) {
        String from = state.player().tileKey();
        MovementResult result = movementRules.move(
                content.world(), from, direction, state.world().occupiedTileKeys());

        return switch (result.outcome()) {
            case MOVED -> {
                Optional<String> requiredItem = content.requiredItemFor(from, direction);
                if (requiredItem.isPresent() && !state.player().inventory().containsKey(requiredItem.get())) {
                    yield new EngineResult.Rejected(RejectionCode.LOCKED);
                }
                String to = result.destination().orElseThrow().key();
                GameState moved = state.withPlayer(state.player().withTileKey(to));
                var door = content.doorFor(from, direction);
                if (door.isPresent() && !state.world().openedObjects().contains(door.get().key())) {
                    if (door.get().behavior().requiresTampering() || door.get().requiredItemKey().filter(key -> !state.player().inventory().containsKey(key)).isPresent())
                        yield new EngineResult.Rejected(RejectionCode.LOCKED);
                    moved = moved.withWorld(moved.world().withOpenedObject(door.get().key()));
                }
                yield accepted(moved, EngineMessage.of(MessageKeys.move(direction)), visibleThings(moved, to));
            }
            case NO_CONNECTION, DESTINATION_NOT_WALKABLE, DESTINATION_BLOCKED ->
                    new EngineResult.Rejected(RejectionCode.MOVE_BLOCKED);
            case COLLISION -> new EngineResult.Rejected(RejectionCode.TILE_OCCUPIED);
            case CURRENT_TILE_MISSING, DESTINATION_TILE_MISSING ->
                    new EngineResult.Rejected(RejectionCode.WORLD_ERROR);
        };
    }

    /** "You can see: Chalk, Blackboard, The Teacher." (E04-01, E04-04). */
    private EngineMessage visibleThings(GameState state, String tileKey) {
        List<String> names = new ArrayList<>();
        state.world().itemsOn(tileKey).forEach((key, amount) ->
                content.item(key).ifPresent(item -> names.add(withAmount(item.name(), amount))));
        content.visibleObjectsOn(tileKey).forEach(object -> names.add(object.name()));
        state.world().npcsOn(tileKey).forEach(key -> content.npc(key).ifPresent(npc -> names.add(npc.name())));
        return names.isEmpty()
                ? EngineMessage.of(MessageKeys.VISIBLE_NONE)
                : EngineMessage.of(MessageKeys.VISIBLE, String.join(", ", names));
    }

    // ----------------------------------------------------------------- look at

    private record Description(String name, String text) {
    }

    private EngineResult lookAt(GameState state, String target) {
        String tile = state.player().tileKey();
        List<Candidate<Description>> candidates = new ArrayList<>();
        for (ItemDefinition item : items(state.world().itemsOn(tile).keySet())) {
            candidates.add(new Candidate<>(item.key(), item.name(), new Description(item.name(), item.description())));
        }
        for (ItemDefinition item : items(state.player().inventory().keySet())) {
            candidates.add(new Candidate<>(item.key(), item.name(), new Description(item.name(), item.description())));
        }
        for (ObjectDefinition object : content.visibleObjectsOn(tile)) {
            if (!object.allowedInteractions().contains("EXAMINE")) continue;
            candidates.add(new Candidate<>(object.key(), object.name(),
                    new Description(object.name(), state.world().openedObjects().contains(object.key())
                            ? object.openedLookText().orElse(object.lookTextOrDescription()) : object.lookTextOrDescription())));
        }
        for (NpcDefinition npc : npcsOn(state, tile)) {
            candidates.add(new Candidate<>(npc.key(), npc.name(), new Description(npc.name(), npc.publicDescription())));
        }

        return switch (resolve(target, candidates)) {
            case Found<Description> found ->
                    accepted(learnFacts(state,found.value().text(),content.visibleObjectsOn(tile).stream().filter(o -> o.name().equals(found.value().name())).findFirst()), EngineMessage.of(MessageKeys.LOOK_AT, found.value().name(), found.value().text()));
            case Ambiguous<Description> ambiguous -> ambiguous(ambiguous.names());
            case NotFound<Description> ignored -> new EngineResult.Rejected(RejectionCode.NOT_HERE);
        };
    }

    // ----------------------------------------------------------------- items

    private EngineResult pickUp(GameState state, String target,int amount) {
        String tile = state.player().tileKey();
        return switch (resolve(target, itemCandidates(state.world().itemsOn(tile).keySet()))) {
            case Found<ItemDefinition> found -> take(state, tile, found.value(),amount);
            case Ambiguous<ItemDefinition> ambiguous -> ambiguous(ambiguous.names());
            case NotFound<ItemDefinition> ignored -> fixedThingNamed(state, tile, target)
                    .<EngineResult>map(name -> new EngineResult.Rejected(RejectionCode.CANNOT_TAKE, name))
                    .orElseGet(() -> new EngineResult.Rejected(RejectionCode.NOT_HERE));
        };
    }

    private EngineResult take(GameState state, String tile, ItemDefinition item,int amount) {
        Map<String, Integer> inventory = new TreeMap<>(state.player().inventory());
        if(state.world().itemsOn(tile).getOrDefault(item.key(),0)<amount) return new EngineResult.Rejected(RejectionCode.NOT_HERE);
        if ((long)inventory.getOrDefault(item.key(), 0) + amount > item.maxStack()) {
            return new EngineResult.Rejected(RejectionCode.STACK_FULL, item.name());
        }
        if (weight(inventory) + item.weight()*amount > content.carryCapacityKg() + WEIGHT_TOLERANCE) {
            return new EngineResult.Rejected(RejectionCode.TOO_HEAVY, item.name());
        }
        inventory.merge(item.key(), amount, Math::addExact);
        Map<String, Integer> onTile = new TreeMap<>(state.world().itemsOn(tile));
        int left=onTile.get(item.key())-amount; if(left==0)onTile.remove(item.key());else onTile.put(item.key(),left);

        GameState next = state.withPlayer(state.player().withInventory(inventory))
                .withWorld(state.world().withItemsOn(tile, onTile));
        return accepted(next, amount==1 ? EngineMessage.of(MessageKeys.PICK_UP,item.name()) : EngineMessage.of("engine.pick-up-many",item.name(),Integer.toString(amount)));
    }

    private EngineResult drop(GameState state, String target) {
        return switch (resolve(target, itemCandidates(state.player().inventory().keySet()))) {
            case Found<ItemDefinition> found -> {
                String tile = state.player().tileKey();
                Map<String, Integer> inventory = new TreeMap<>(state.player().inventory());
                removeOne(inventory, found.value().key());
                Map<String, Integer> onTile = new TreeMap<>(state.world().itemsOn(tile));
                onTile.merge(found.value().key(), 1, Integer::sum);

                GameState next = state.withPlayer(state.player().withInventory(inventory))
                        .withWorld(state.world().withItemsOn(tile, onTile));
                yield accepted(next, EngineMessage.of(MessageKeys.DROP, found.value().name()));
            }
            case Ambiguous<ItemDefinition> ambiguous -> ambiguous(ambiguous.names());
            case NotFound<ItemDefinition> ignored -> new EngineResult.Rejected(RejectionCode.NOT_CARRIED);
        };
    }

    /** Lists the backpack and its weight, e.g. "Weight: 0.65 / 20 kg" (E05-04, E05-09). */
    private EngineResult inventoryCommand(GameState state) {
        Map<String, Integer> inventory = state.player().inventory();
        List<String> names = new ArrayList<>();
        inventory.forEach((key, amount) ->
                names.add(withAmount(content.item(key).map(ItemDefinition::name).orElse(key), amount)));
        EngineMessage contents = names.isEmpty()
                ? EngineMessage.of(MessageKeys.INVENTORY_EMPTY)
                : EngineMessage.of(MessageKeys.INVENTORY, String.join(", ", names));
        // Weight and limit come from the same view the frontend gets, so text and data match.
        InventoryView view = inventory(state);
        return accepted(state, contents, EngineMessage.of(MessageKeys.INVENTORY_WEIGHT,
                kilograms(view.weightKg()), kilograms(view.capacityKg())));
    }

    // ----------------------------------------------------------------- use and combine

    private record UseTarget(String key, boolean object) {
    }

    /** USE_ITEM and COMBINE_ITEMS: the result is decided only by recipes.yaml (E05-06, E05-07). */
    @SuppressWarnings("OptionalUsedAsFieldOrParameterType")
    private EngineResult use(GameState state, String itemReference, Optional<String> targetReference) {
        CarriedItem item = carried(state, itemReference);
        if (item.rejection() != null) {
            return item.rejection();
        }
        ItemDefinition first = item.item();
        if (targetReference.isEmpty()) {
            return applyRecipe(state, content.recipeFor(Set.of(first.key()), Optional.empty()));
        }

        String tile = state.player().tileKey();
        List<Candidate<UseTarget>> candidates = new ArrayList<>();
        for (ItemDefinition carried : items(state.player().inventory().keySet())) {
            candidates.add(new Candidate<>(carried.key(), carried.name(), new UseTarget(carried.key(), false)));
        }
        for (ObjectDefinition object : content.visibleObjectsOn(tile)) {
            candidates.add(new Candidate<>(object.key(), object.name(), new UseTarget(object.key(), true)));
        }

        return switch (resolve(targetReference.get(), candidates)) {
            case Found<UseTarget> found when found.value().object() -> {
                var object = content.object(found.value().key()).orElseThrow();
                if (!object.allowedInteractions().contains("USE")) yield new EngineResult.Rejected(RejectionCode.NO_EFFECT);
                if(object.behavior().containsItemKey().isPresent()) {
                    if(object.behavior().requiredUseItemKey().filter(key -> !key.equals(first.key())).isPresent()) yield new EngineResult.Rejected(RejectionCode.NO_EFFECT);
                    if(state.world().claimedObjects().contains(object.key())) yield new EngineResult.Rejected(RejectionCode.NO_EFFECT);
                    String key=object.behavior().containsItemKey().orElseThrow();
                    try { var next=ItemGrants.apply(content,state,List.of(new at.htl.textadventure.worlddefinition.GameplayDefinitions.ItemGrant(key,1)));
                        yield accepted(next.withWorld(next.world().claim(object.key())),EngineMessage.of(MessageKeys.RECIPE_RESULT,content.item(key).orElseThrow().name()));
                    } catch(ItemGrants.Rejected rejected) { yield rejected.rejection(); }
                }
                var recipe = content.recipeFor(Set.of(first.key()), Optional.of(object.key()));
                if (recipe.isPresent()) yield applyRecipe(state,recipe);
                if (object.requiredItemKey().filter(first.key()::equals).isPresent())
                    yield open(state, object.key(), Optional.of(first.key()));
                yield new EngineResult.Rejected(RejectionCode.NO_EFFECT);
            }
            case Found<UseTarget> found when found.value().key().equals(first.key()) ->
                    new EngineResult.Rejected(RejectionCode.NO_EFFECT);
            case Found<UseTarget> found ->
                    applyRecipe(state, content.recipeFor(Set.of(first.key(), found.value().key()), Optional.empty()));
            case Ambiguous<UseTarget> ambiguous -> ambiguous(ambiguous.names());
            case NotFound<UseTarget> ignored -> new EngineResult.Rejected(RejectionCode.NOT_HERE);
        };
    }

    @SuppressWarnings("OptionalUsedAsFieldOrParameterType")
    private EngineResult applyRecipe(GameState state, Optional<RecipeDefinition> found) {
        if (found.isEmpty()) {
            return new EngineResult.Rejected(RejectionCode.NO_EFFECT);
        }
        RecipeDefinition recipe = found.get();
        if (recipe.opensTarget() && state.world().openedObjects().contains(recipe.targetObjectKey().orElseThrow()))
            return new EngineResult.Rejected(RejectionCode.NO_EFFECT);
        GameState effected = recipe.opensTarget() ? state.withWorld(state.world().withOpenedObject(recipe.targetObjectKey().orElseThrow())) : state;
        Map<String, Integer> inventory = new TreeMap<>(state.player().inventory());
        for(String input:recipe.inputItemKeys()) if(inventory.getOrDefault(input,0)<recipe.inputQuantities().getOrDefault(input,1)) return new EngineResult.Rejected(RejectionCode.NOT_CARRIED);
        if (recipe.consumeInputs()) for(String input:recipe.inputItemKeys()) {
            int left=inventory.get(input)-recipe.inputQuantities().getOrDefault(input,1);if(left==0)inventory.remove(input);else inventory.put(input,left);
        }

        if (recipe.resultItemKey().isEmpty()) {
            return accepted(effected.withPlayer(state.player().withInventory(inventory)),
                    EngineMessage.of(MessageKeys.RECIPE_DONE, recipe.name()));
        }
        ItemDefinition result = content.item(recipe.resultItemKey().get()).orElseThrow();
        if ((long)inventory.getOrDefault(result.key(), 0) + recipe.resultQuantity() > result.maxStack()) {
            return new EngineResult.Rejected(RejectionCode.STACK_FULL, result.name());
        }
        inventory.merge(result.key(), recipe.resultQuantity(), Math::addExact);
        if (weight(inventory) > content.carryCapacityKg() + WEIGHT_TOLERANCE) {
            return new EngineResult.Rejected(RejectionCode.TOO_HEAVY, result.name());
        }
        return accepted(effected.withPlayer(state.player().withInventory(inventory)),
                EngineMessage.of(MessageKeys.RECIPE_RESULT, result.name()));
    }

    // ----------------------------------------------------------------- talk

    /**
     * Shows the NPC's current dialog node (E06-02). Progress is stored per player (E06-08).
     */
    private EngineResult talk(GameState state, String target) {
        String tile = state.player().tileKey();
        List<Candidate<NpcDefinition>> candidates = new ArrayList<>();
        for (NpcDefinition npc : npcsOn(state, tile)) {
            candidates.add(new Candidate<>(npc.key(), npc.name(), npc));
        }

        return switch (TargetResolver.resolveNpc(target, candidates, this::isStableKey)) {
            case Found<NpcDefinition> found -> converse(state, found.value());
            case Ambiguous<NpcDefinition> ambiguous -> ambiguous(ambiguous.names());
            case NotFound<NpcDefinition> ignored -> new EngineResult.Rejected(RejectionCode.NOT_HERE);
        };
    }

    private EngineResult converse(GameState state, NpcDefinition npc) {
        var definition = npc.dialogKey().flatMap(content::dialog);
        if (definition.isEmpty()) {
            return accepted(state, EngineMessage.of(MessageKeys.TALK_SILENT, npc.name()));
        }
        var dialog = definition.orElseThrow();
        var shown = dialog.node(state.player().shownDialogNodes().get(npc.key()));
        if (shown.isEmpty()) {
            // Older saves can have a continuation without a last shown node.
            return showNode(state, npc, dialog.node(state.player().dialogNodes().get(npc.key())).orElse(dialog.start()));
        }

        var node = shown.orElseThrow();
        var continuations = node.choices().stream()
                .map(DialogDefinition.Choice::nextNodeKey).flatMap(Optional::stream).distinct().toList();
        if (continuations.isEmpty()) return showNode(state, npc, dialog.start());

        // Keep the shortcut for a single unconditional route. Branches and item-gated steps need an answer.
        boolean needsAnswer = continuations.size() > 1 || node.choices().stream()
                .anyMatch(choice -> choice.nextNodeKey().isPresent() && choice.requiredItemKey().isPresent());
        return showNode(state, npc, needsAnswer ? node : dialog.node(continuations.getFirst()).orElseThrow());
    }

    private EngineResult showNode(GameState state,NpcDefinition npc,DialogDefinition.Node node) {

        List<EngineMessage> messages = new ArrayList<>();
        String grantKey = npc.key().length() + ":" + npc.key() + ":" + node.key();
        GameState granted = state;
        if (!node.giveItems().isEmpty() && !state.player().receivedDialogGrants().contains(grantKey)) {
            try { granted = ItemGrants.apply(content, state, node.giveItems()); }
            catch (ItemGrants.Rejected rejected) { return rejected.rejection(); }
            granted = granted.withPlayer(granted.player().withReceivedGrant(grantKey));
            for (var gift : node.giveItems()) messages.add(EngineMessage.of("engine.received-item",
                    content.item(gift.itemKey()).orElseThrow().name(), Integer.toString(gift.amount())));
        }
        granted=learnFacts(granted,node.text(),Optional.empty());
        messages.add(EngineMessage.of(MessageKeys.TALK, npc.name(), node.text()));
        var inventory = granted.player().inventory();
        var answers = java.util.stream.IntStream.range(0, node.choices().size())
                .filter(i -> node.choices().get(i).requiredItemKey().filter(key -> !inventory.containsKey(key)).isEmpty())
                .mapToObj(i -> (i + 1) + ": " + node.choices().get(i).text()).toList();
        if (!answers.isEmpty()) messages.add(EngineMessage.of(MessageKeys.TALK_CHOICES, String.join(" / ", answers), npc.name()));
        String nextNode = node.choices().stream()
                .map(DialogDefinition.Choice::nextNodeKey)
                .flatMap(Optional::stream)
                .findFirst()
                .orElse(node.key());

        return new EngineResult.Accepted(
                granted.withPlayer(granted.player().withDialogNode(npc.key(), nextNode).withShownDialog(npc.key(),node.key())), messages);
    }

    private EngineResult choose(GameState state,GameCommand.Choose command) {
        var candidates=npcsOn(state,state.player().tileKey()).stream().map(n -> new Candidate<>(n.key(),n.name(),n)).toList();
        return switch(TargetResolver.resolveNpc(command.npc(), candidates, this::isStableKey)) {
            case Found<NpcDefinition> found -> {
                var npc=found.value(); var dialog=npc.dialogKey().flatMap(content::dialog);
                var shown=dialog.flatMap(d -> d.node(state.player().shownDialogNodes().get(npc.key())));
                if(shown.isEmpty() || command.choice()>shown.get().choices().size()) yield new EngineResult.Rejected(RejectionCode.NO_EFFECT);
                var choice=shown.get().choices().get(command.choice()-1);
                if(choice.requiredItemKey().filter(key -> !state.player().inventory().containsKey(key)).isPresent()) yield new EngineResult.Rejected(RejectionCode.NOT_CARRIED);
                if(choice.nextNodeKey().isEmpty()) yield accepted(state.withPlayer(state.player()
                        .withDialogNode(npc.key(),dialog.orElseThrow().start().key()).withShownDialog(npc.key(),null)),
                        EngineMessage.of("engine.talk.end",npc.name()));
                yield showNode(state,npc,dialog.orElseThrow().node(choice.nextNodeKey().orElseThrow()).orElseThrow());
            }
            case Ambiguous<NpcDefinition> ambiguous -> ambiguous(ambiguous.names());
            case NotFound<NpcDefinition> ignored -> new EngineResult.Rejected(RejectionCode.NOT_HERE);
        };
    }

    private EngineResult open(GameState state, String target, Optional<String> usingKey) {
        var candidates = content.visibleObjectsOn(state.player().tileKey()).stream()
                .map(o -> new Candidate<>(o.key(), o.name(), o)).toList();
        return switch (resolve(target, candidates)) {
            case Found<ObjectDefinition> found -> {
                var object = found.value();
                if (!object.allowedInteractions().contains("OPEN")) yield new EngineResult.Rejected(RejectionCode.NO_EFFECT);
                if (state.world().openedObjects().contains(object.key())) yield accepted(state, EngineMessage.of("engine.already-open",object.name()));
                if (object.behavior().requiresTampering() || object.requiredItemKey().filter(key -> !state.player().inventory().containsKey(key)
                        || usingKey.filter(k -> !k.equals(key)).isPresent()).isPresent()) yield new EngineResult.Rejected(RejectionCode.LOCKED);
                yield accepted(state.withWorld(state.world().withOpenedObject(object.key())),EngineMessage.of("engine.open",object.name()));
            }
            case Ambiguous<ObjectDefinition> ambiguous -> ambiguous(ambiguous.names());
            case NotFound<ObjectDefinition> ignored -> new EngineResult.Rejected(RejectionCode.NOT_HERE);
        };
    }

    private EngineResult give(EngineRequest request, GameCommand.Give command) {
        var state = request.gameState();
        var item = carried(state, command.item());
        if (item.rejection() != null) return item.rejection();
        var candidates = npcsOn(state,state.player().tileKey()).stream()
                .map(n -> new Candidate<>(n.key(),n.name(),n)).toList();
        return switch (TargetResolver.resolveNpc(command.npc(), candidates, this::isStableKey)) {
            case Found<NpcDefinition> found -> {
                var delivery = at.htl.textadventure.domain.QuestProgressRules.delivery(content.quests(),request.quests(),
                        item.item().key(),found.value().key(),state.player().inventory());
                if (delivery.isEmpty()) yield new EngineResult.Rejected(RejectionCode.NO_EFFECT);
                var inventory = new TreeMap<>(state.player().inventory());
                int remaining = inventory.get(item.item().key()) - delivery.get().amount();
                if (remaining == 0) inventory.remove(item.item().key()); else inventory.put(item.item().key(),remaining);
                yield accepted(state.withPlayer(state.player().withInventory(inventory)),
                        EngineMessage.of("engine.give",item.item().name(),found.value().name(),Integer.toString(delivery.get().amount())));
            }
            case Ambiguous<NpcDefinition> ambiguous -> ambiguous(ambiguous.names());
            case NotFound<NpcDefinition> ignored -> new EngineResult.Rejected(RejectionCode.NOT_HERE);
        };
    }

    private GameState learnFacts(GameState state,String text,Optional<ObjectDefinition> examined) {
        var progress=state.player().story();
        for(var quest:content.quests()) for(var objective:quest.objectives()) if(objective.objectiveType().equals("FIND_INFORMATION")) {
            String target=objective.targetKey();
            String label=content.npc(target).map(n -> n.name().substring(n.name().lastIndexOf(' ')+1)).orElse(content.roomName(target));
            boolean mentioned=java.util.regex.Pattern.compile("(?iu)(?<![\\p{L}\\p{N}])"+java.util.regex.Pattern.quote(label)+"(?![\\p{L}\\p{N}])").matcher(text).find();
            if(mentioned || examined.filter(o -> content.roomFor(o.tileKey()).equals(target)).isPresent()) progress=progress.learn(target);
        }
        return state.withPlayer(state.player().withStory(progress));
    }
    private EngineResult interact(EngineRequest request,GameCommand.Interact command) {
        var state=request.gameState();
        var candidates=content.visibleObjectsOn(state.player().tileKey()).stream().map(o -> new Candidate<>(o.key(),o.name(),o)).toList();
        return switch(resolve(command.target(),candidates)) {
            case Found<ObjectDefinition> found -> {
                var object=found.value();
                if(!object.allowedInteractions().contains(command.interaction())) yield new EngineResult.Rejected(RejectionCode.NO_EFFECT);
                var next=state.withPlayer(state.player().withStory(state.player().story().interact(object.key())));
                if(command.interaction().equals("PET")) {
                    int limit=object.behavior().petsRequired();if(limit<1) yield new EngineResult.Rejected(RejectionCode.NO_EFFECT);
                    int count=state.player().story().counters().getOrDefault(object.key(),0)%limit+1;
                    next=next.withPlayer(next.player().withStory(next.player().story().count(object.key(),count%limit)));
                    String text="";
                    if(count==limit) {
                        String objective=content.quests().stream().filter(q -> request.quests().containsKey(q.key()) && request.quests().get(q.key()).status().equals("ACTIVE"))
                                .flatMap(q -> q.objectives().stream().filter(o -> !request.quests().get(q.key()).completedObjectives().contains(o.key()))).map(o -> o.key()).findFirst()
                                .orElse(object.behavior().hints().isEmpty()?"":object.behavior().hints().getFirst().objectiveKey());
                        text=object.behavior().hints().stream().filter(h -> h.objectiveKey().equals(objective)).map(h -> h.text()).findFirst().orElse("");
                    }
                    yield text.isEmpty() ? accepted(next,EngineMessage.of("engine.pet",object.name())) : accepted(next,EngineMessage.of("engine.hint",object.name(),text));
                }
                if(object.behavior().requiresTampering()) next=next.withWorld(next.world().withOpenedObject(object.key()));
                yield accepted(next,EngineMessage.of("engine.interact",object.name()));
            }
            case Ambiguous<ObjectDefinition> ambiguous -> ambiguous(ambiguous.names());
            case NotFound<ObjectDefinition> ignored -> new EngineResult.Rejected(RejectionCode.NOT_HERE);
        };
    }
    private EngineResult shop(GameState state,String npcReference,String itemReference,Optional<String> requested,int amount) {
        var npcs=npcsOn(state,state.player().tileKey()).stream().map(n -> new Candidate<>(n.key(),n.name(),n)).toList();
        return switch(resolve(npcReference,npcs)) {
            case Found<NpcDefinition> found -> {
                var item=resolve(itemReference,itemCandidates(content.items().stream().map(ItemDefinition::key).toList()));
                String offered=item instanceof Found<ItemDefinition> f ? f.value().key() : EconomyRules.currency(content,itemReference).orElse(null);
                if(offered==null) yield new EngineResult.Rejected(RejectionCode.NO_EFFECT);
                try {
                    GameState next;
                    if(requested.isPresent()) {
                        var target=resolve(requested.get(),itemCandidates(content.economy().values().keySet()));
                        String key=target instanceof Found<ItemDefinition> f ? f.value().key() : EconomyRules.currency(content,requested.get()).orElse(null);
                        if(key==null) yield new EngineResult.Rejected(RejectionCode.NO_EFFECT);
                        next=EconomyRules.exchange(content,state,found.value().key(),offered,key,amount);
                    } else next=EconomyRules.buy(content,state,found.value().key(),offered,amount);
                    yield accepted(next,EngineMessage.of("engine.trade",found.value().name()));
                } catch(ItemGrants.Rejected rejected) { yield rejected.rejection(); }
            }
            case Ambiguous<NpcDefinition> ambiguous -> ambiguous(ambiguous.names());
            case NotFound<NpcDefinition> ignored -> new EngineResult.Rejected(RejectionCode.NOT_HERE);
        };
    }

    // ----------------------------------------------------------------- helpers

    private record CarriedItem(ItemDefinition item, EngineResult rejection) {
    }

    private CarriedItem carried(GameState state, String reference) {
        return switch (resolve(reference, itemCandidates(state.player().inventory().keySet()))) {
            case Found<ItemDefinition> found -> new CarriedItem(found.value(), null);
            case Ambiguous<ItemDefinition> ambiguous -> new CarriedItem(null, ambiguous(ambiguous.names()));
            case NotFound<ItemDefinition> ignored ->
                    new CarriedItem(null, new EngineResult.Rejected(RejectionCode.NOT_CARRIED));
        };
    }

    /** Name of an object or NPC on the tile that matches, used for "You cannot take that". */
    private Optional<String> fixedThingNamed(GameState state, String tile, String reference) {
        List<Candidate<String>> candidates = new ArrayList<>();
        content.visibleObjectsOn(tile).forEach(object -> candidates.add(new Candidate<>(object.key(), object.name(), object.name())));
        npcsOn(state, tile).forEach(npc -> candidates.add(new Candidate<>(npc.key(), npc.name(), npc.name())));
        return resolve(reference, candidates) instanceof Found<String>(String name)
                ? Optional.of(name)
                : Optional.empty();
    }

    private <T> Resolution<T> resolve(String reference, List<Candidate<T>> candidates) {
        return TargetResolver.resolve(reference, candidates, this::isStableKey);
    }

    /** True if this is the key of any item, object or NPC in the game, visible or not. */
    private boolean isStableKey(String reference) {
        return content.item(reference).isPresent()
                || content.object(reference).isPresent()
                || content.npc(reference).isPresent();
    }

    private List<Candidate<ItemDefinition>> itemCandidates(Collection<String> keys) {
        return items(keys).stream().map(item -> new Candidate<>(item.key(), item.name(), item)).toList();
    }

    private List<ItemDefinition> items(Collection<String> keys) {
        return keys.stream().map(content::item).flatMap(Optional::stream).toList();
    }

    private List<NpcDefinition> npcsOn(GameState state, String tile) {
        return state.world().npcsOn(tile).stream().map(content::npc).flatMap(Optional::stream).toList();
    }

    private double weight(Map<String, Integer> inventory) {
        return inventory.entrySet().stream()
                .mapToDouble(entry -> content.item(entry.getKey()).map(ItemDefinition::weight).orElse(0.0)
                        * entry.getValue())
                .sum();
    }

    private static void removeOne(Map<String, Integer> amounts, String key) {
        amounts.computeIfPresent(key, (ignored, amount) -> amount > 1 ? amount - 1 : null);
    }

    private static String withAmount(String name, int amount) {
        return amount > 1 ? name + " (" + amount + ")" : name;
    }

    private static String kilograms(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    private static EngineResult ambiguous(List<String> names) {
        String joined = names.size() == 1 ? names.getFirst()
                : String.join(", ", names.subList(0, names.size() - 1)) + " or " + names.getLast();
        return new EngineResult.Rejected(RejectionCode.AMBIGUOUS, joined);
    }

    private static EngineResult accepted(GameState state, EngineMessage... messages) {
        return new EngineResult.Accepted(state, List.of(messages));
    }
}
