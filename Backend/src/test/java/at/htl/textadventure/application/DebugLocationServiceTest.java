package at.htl.textadventure.application;

import at.htl.textadventure.application.DebugLocationService.DebugLocation;
import at.htl.textadventure.application.game.GameBoundaryException;
import at.htl.textadventure.domain.player.PlayerIdentity;
import at.htl.textadventure.persistence.PlayerState;
import at.htl.textadventure.persistence.PlayerStateRepository;
import at.htl.textadventure.persistence.RoomDefinition;
import at.htl.textadventure.persistence.TileDefinition;
import at.htl.textadventure.persistence.WorldDefinitionRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class DebugLocationServiceTest {
    private final PlayerStateRepository players = mock(PlayerStateRepository.class);
    private final WorldDefinitionRepository definitions = mock(WorldDefinitionRepository.class);
    private final DebugLocationService service = new DebugLocationService(players, definitions);
    private final PlayerIdentity identity = new PlayerIdentity(UUID.randomUUID(), "Explorer");

    private void savedAt(String tileKey) {
        when(players.findById(identity.id()))
                .thenReturn(Optional.of(new PlayerState(identity.id(), "school", "Explorer", tileKey, 3)));
    }

    @Test
    @DisplayName("E02-01: reports the saved tile with its authored x/y/z and room")
    void reportsSavedTileCoordinates() {
        savedAt("og14-30-1");
        when(definitions.findTile("school", "og14-30-1")).thenReturn(Optional.of(
                new TileDefinition("school", "og14-30-1", "og14", 30, 1, 1, "Front desk", true)));
        when(definitions.findRoom("school", "og14"))
                .thenReturn(Optional.of(new RoomDefinition("school", "og14", "OG14", "Classroom")));

        assertThat(service.location(identity))
                .isEqualTo(new DebugLocation("school", "og14", "OG14", "og14-30-1", 30, 1, 1));
    }

    @Test
    @DisplayName("negative floors such as the bunker are reported unchanged")
    void reportsNegativeFloor() {
        savedAt("bunker-44-2");
        when(definitions.findTile("school", "bunker-44-2")).thenReturn(Optional.of(
                new TileDefinition("school", "bunker-44-2", "bunker", 44, 2, -1, "Dark", true)));
        when(definitions.findRoom("school", "bunker")).thenReturn(Optional.empty());

        var location = service.location(identity);
        assertThat(location.z()).isEqualTo(-1);
        assertThat(location.roomName()).isNull();
    }

    @Test
    @DisplayName("an identity without saved player state is not spawned and reports PLAYER_NOT_READY")
    void rejectsUnassociatedIdentity() {
        when(players.findById(identity.id())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.location(identity))
                .isInstanceOfSatisfying(GameBoundaryException.class,
                        failure -> assertThat(failure.reason()).isEqualTo(GameBoundaryException.Reason.PLAYER_NOT_READY));
        verify(players, never()).createIfAbsent(any(), any(), any(), any());
        verifyNoInteractions(definitions);
    }

    @Test
    @DisplayName("a saved tile missing from the definitions reports WORLD_UNAVAILABLE")
    void rejectsUnknownTile() {
        savedAt("removed-tile");
        when(definitions.findTile("school", "removed-tile")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.location(identity))
                .isInstanceOfSatisfying(GameBoundaryException.class,
                        failure -> assertThat(failure.reason()).isEqualTo(GameBoundaryException.Reason.WORLD_UNAVAILABLE));
    }

    @Test
    @DisplayName("database failures are translated to WORLD_UNAVAILABLE")
    void translatesDatabaseFailure() {
        when(players.findById(identity.id())).thenThrow(new DataAccessResourceFailureException("down"));

        assertThatThrownBy(() -> service.location(identity))
                .isInstanceOfSatisfying(GameBoundaryException.class,
                        failure -> assertThat(failure.reason()).isEqualTo(GameBoundaryException.Reason.WORLD_UNAVAILABLE));
    }
}
