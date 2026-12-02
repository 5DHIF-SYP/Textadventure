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
}
