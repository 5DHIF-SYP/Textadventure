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
    public PersistentGameRuntime(GameplayStore store) { this.store=store; }
    @Override public GameEngine engineFor(String world) {
        return new DefaultGameEngine(GameplayYamlLoader.content(store.content(world),store.map(world)));
    }
    @Override public GameState load(PlayerState player) { return store.load(player); }
    @Override public void save(PlayerState previous,GameState before,GameState after) { store.save(previous,before,after); }
    @Override public java.util.Optional<at.htl.textadventure.ai.InterpretationContext> interpretationContext(PlayerState player,GameState state) {
        return java.util.Optional.of(at.htl.textadventure.ai.InterpretationContext.from(state,
                GameplayYamlLoader.content(store.content(player.worldKey()),store.map(player.worldKey()))));
    }
    @Override public GameView enrich(GameView view,PlayerState player,GameState state) {
        var definitions=store.content(player.worldKey());
        String tile=state.player().tileKey();
        var objects=new java.util.ArrayList<GameView.VisibleEntity>();
        definitions.objects().stream().filter(o -> o.tileKey().equals(tile))
                .forEach(o -> objects.add(new GameView.VisibleEntity(o.name(),o.description())));
        definitions.items().stream().filter(i -> state.world().itemsOn(tile).containsKey(i.key()))
                .forEach(i -> objects.add(new GameView.VisibleEntity(i.name(),i.description())));
        objects.sort(java.util.Comparator.comparing(GameView.VisibleEntity::name));
        var npcs=definitions.npcs().stream().filter(n -> state.world().npcsOn(tile).contains(n.key()))
                .sorted(java.util.Comparator.comparing(at.htl.textadventure.worlddefinition.NpcDefinition::key))
                .map(n -> new GameView.VisibleEntity(n.name(),n.description())).toList();
        var players=store.visiblePlayerNames(player.worldKey(),tile,player.playerId()).stream().map(GameView.VisiblePlayer::new).toList();
        return new GameView(view.location(),view.directions(),view.gameTime(),objects,npcs,players);
    }
}
