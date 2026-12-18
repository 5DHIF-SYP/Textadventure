package at.htl.textadventure.application;

import at.htl.textadventure.application.game.GameViewProjector;
import at.htl.textadventure.api.dto.GameViewResponse;
import at.htl.textadventure.persistence.*;
import at.htl.textadventure.time.*;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;
import java.time.*;
import java.util.Optional;
import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.assertThat;

class GameViewClockTest {
    @Test
    void e0803ProjectsAuthoritativeDateAndTimeWithoutDerivingTimeInClient() {
        var definitions = mock(WorldDefinitionRepository.class);
        var clock = mock(GameClockService.class);
        when(definitions.findTile("world", "tile")).thenReturn(Optional.of(
                new TileDefinition("world", "tile", "room", 0, 0, 0, "Tile", true)));
        when(definitions.findRoom("world", "room")).thenReturn(Optional.of(new RoomDefinition("world", "room", "Hall", "")));
        when(clock.current("world")).thenReturn(new GameTime(LocalDate.of(2000, 9, 2), LocalTime.of(0, 1), 2,
                Duration.ofDays(1), 1));
        var response = GameViewResponse.from(new GameViewProjector(definitions, new StaticMessageSource(), clock).location("world", "tile"));
        assertThat(response.gameTime().day()).isEqualTo(2);
        assertThat(response.gameTime().date()).isEqualTo("2000-09-02");
        assertThat(response.gameTime().time()).isEqualTo("00:01");
        verify(clock).current("world");
    }

    @Test
    void e1304ProjectsOwnTileCoordinateForThePersistentMapMarker() {
        var definitions = mock(WorldDefinitionRepository.class);
        var clock = mock(GameClockService.class);
        when(definitions.findTile("world", "og-tile")).thenReturn(Optional.of(
                new TileDefinition("world", "og-tile", "room", 32, 2, 1, "Upper hall", true)));
        when(definitions.findRoom("world", "room")).thenReturn(Optional.of(new RoomDefinition("world", "room", "Main Hall OG", "")));
        when(clock.current("world")).thenReturn(new GameTime(LocalDate.of(2000, 9, 1), LocalTime.of(8, 0), 1,
                Duration.ofDays(1), 1));
        var response = GameViewResponse.from(new GameViewProjector(definitions, new StaticMessageSource(), clock).location("world", "og-tile"));
        assertThat(response.location().position()).isEqualTo(new at.htl.textadventure.application.game.GameView.Position(32, 2, 1));
    }
}
