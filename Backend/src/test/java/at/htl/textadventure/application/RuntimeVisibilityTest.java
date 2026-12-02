package at.htl.textadventure.application;

import at.htl.textadventure.application.game.*;
import at.htl.textadventure.engine.*;
import at.htl.textadventure.persistence.GameplayStore;
import at.htl.textadventure.worlddefinition.importer.*;
import org.junit.jupiter.api.Test;
import java.nio.file.Path;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class RuntimeVisibilityTest {
    @Test void nfr05E1305OnlyProjectsVisibleEntitiesAndUpdatesAfterPickup() {
        var source=Path.of("../Story/content-yaml");
        var world=new WorldYamlLoader().load(source);
        var defs=new GameplayYamlLoader().load(source,world);
        var store=mock(GameplayStore.class);
        when(store.content("main-world")).thenReturn(defs);
        var player=new at.htl.textadventure.persistence.PlayerState(UUID.randomUUID(),"main-world","Alice","main-hall-1-0",0);
        when(store.visiblePlayerNames("main-world","main-hall-1-0",player.playerId())).thenReturn(List.of("Bob"));
        var state=new GameState(PlayerState.startingAt(player.currentTileKey()),WorldState.initial(GameplayYamlLoader.content(defs,world)));
        var basic=new GameView(new GameView.Location("Hall","Current tile"),Map.of());
        var runtime=new PersistentGameRuntime(store);
        var first=runtime.enrich(basic,player,state);
        assertThat(first.objects()).extracting(GameView.VisibleEntity::name).containsExactly("Chalk");
        assertThat(first.npcs()).isEmpty();
        assertThat(first.players()).containsExactly(new GameView.VisiblePlayer("Bob"));
        var picked=state.withWorld(state.world().withItemsOn(player.currentTileKey(),Map.of()));
        assertThat(runtime.enrich(basic,player,picked).objects()).isEmpty();
    }
}
