package at.htl.textadventure.application.game;

import at.htl.textadventure.engine.*;
import at.htl.textadventure.persistence.GameplayStore;
import at.htl.textadventure.persistence.PlayerState;
import at.htl.textadventure.worlddefinition.importer.GameplayYamlLoader;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Restores every field used by the existing engine; no mutable in-process world cache. */
@Component
@ConditionalOnProperty(name = "app.world-content.path")
public class PersistentGameRuntime implements GameRuntime {
    private final GameplayStore store;
    private final at.htl.textadventure.time.GameClockService clock;
    private final org.springframework.context.MessageSource messages;
    public PersistentGameRuntime(GameplayStore store, at.htl.textadventure.time.GameClockService clock,org.springframework.context.MessageSource messages) { this.store=store; this.clock=clock; this.messages=messages; }
    @Override public GameEngine engineFor(String world) {
        return new DefaultGameEngine(GameplayYamlLoader.content(store.content(world),store.map(world)));
    }
    @Override public GameState load(PlayerState player) {
        var state=store.load(player);
        var definitions=store.content(player.worldKey());
        if (definitions.schedules().isEmpty()) return state;
        var now=clock.current(player.worldKey());
        var tiles=at.htl.textadventure.domain.DailyScheduleRules.locations(definitions,state.world().npcTileKeys(),java.time.LocalDateTime.of(now.date(),now.time()));
        return state.withWorld(state.world().withNpcTiles(tiles));
    }
    @Override public java.util.Map<String,at.htl.textadventure.domain.QuestProgressRules.Progress> quests(PlayerState player) { return store.quests(player.playerId()); }
    @Override public void save(PlayerState previous,GameState before,GameState after) { store.save(previous,before,after); }
    @Override public java.util.Optional<at.htl.textadventure.ai.InterpretationContext> interpretationContext(PlayerState player,GameState state) {
        return java.util.Optional.of(at.htl.textadventure.ai.InterpretationContext.from(state,
                GameplayYamlLoader.content(store.content(player.worldKey()),store.map(player.worldKey()))));
    }
    @Override public GameView enrich(GameView view,PlayerState player,GameState state) {
        var definitions=store.content(player.worldKey());
        String tile=state.player().tileKey();
        var content=GameplayYamlLoader.content(definitions,store.map(player.worldKey()));
        var objects=new java.util.ArrayList<GameView.VisibleEntity>();
        content.visibleObjectsOn(tile).stream()
                .forEach(o -> objects.add(new GameView.VisibleEntity(o.name(),state.world().openedObjects().contains(o.key()) ? o.openedLookText().orElse(o.description()) : o.description())));
        definitions.items().stream().filter(i -> state.world().itemsOn(tile).containsKey(i.key()))
                .forEach(i -> objects.add(new GameView.VisibleEntity(i.name(),i.description())));
        objects.sort(java.util.Comparator.comparing(GameView.VisibleEntity::name));
        var npcs=definitions.npcs().stream().filter(n -> state.world().npcsOn(tile).contains(n.key()))
                .sorted(java.util.Comparator.comparing(at.htl.textadventure.worlddefinition.NpcDefinition::key))
                .map(n -> new GameView.VisibleEntity(n.name(),n.publicDescription())).toList();
        var players=store.visiblePlayerNames(player.worldKey(),tile,player.playerId()).stream().map(GameView.VisiblePlayer::new).toList();
        var interactions=new java.util.ArrayList<String>();
        for(var object:content.visibleObjectsOn(tile)) {
            for(var verb:new java.util.TreeSet<>(object.allowedInteractions())) {
                if(verb.equals("OPEN") && state.world().openedObjects().contains(object.key())) continue;
                interactions.add(messages.getMessage("game.interaction."+verb.toLowerCase(java.util.Locale.ROOT),new Object[]{object.name()},java.util.Locale.ENGLISH));
            }
        }
        definitions.items().stream().filter(i -> state.world().itemsOn(tile).containsKey(i.key()))
                .forEach(i -> interactions.add(messages.getMessage("game.interaction.take",new Object[]{i.name()},java.util.Locale.ENGLISH)));
        for(var shop:definitions.economy().shops()) if(state.world().npcsOn(tile).contains(shop.npcKey())) {
            for(var offer:shop.unitPrices().entrySet()) interactions.add(messages.getMessage("game.interaction.buy",new Object[]{content.item(offer.getKey()).orElseThrow().name(),content.npc(shop.npcKey()).orElseThrow().name(),shop.price(offer.getKey(),1)},java.util.Locale.ENGLISH));
        }
        for(var npc:npcs) interactions.add(messages.getMessage("game.interaction.talk",new Object[]{npc.name()},java.util.Locale.ENGLISH));
        interactions.sort(String::compareTo);
        return new GameView(view.location(),view.directions(),view.gameTime(),objects,npcs,players,interactions);
    }
}
