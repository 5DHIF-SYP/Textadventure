package at.htl.textadventure.api;

import at.htl.textadventure.api.session.CurrentPlayerResolver;
import at.htl.textadventure.application.GameStartService;
import at.htl.textadventure.application.session.*;
import at.htl.textadventure.domain.player.PlayerIdentity;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import java.time.Instant;
import java.util.UUID;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(GameStartController.class)
class GameStartControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean CurrentPlayerResolver resolver;
    @MockitoBean GameStartService game;
    @Test void e0206StartsOnlyServerResolvedIdentityAndIgnoresSpoofedIds() throws Exception {
        var player=new PlayerIdentity(UUID.randomUUID(),"Explorer");
        when(resolver.resolve(any())).thenReturn(new StoredPlayerSession(player,Instant.MAX));
        mvc.perform(post("/api/game/start").queryParam("playerId",UUID.randomUUID().toString()))
                .andExpect(status().isNoContent()).andExpect(header().string("Cache-Control","no-store"));
        verify(game).start(player);
    }
    @Test void nfr05RequiresAuthenticationAndNeverMutatesOnGet() throws Exception {
        when(resolver.resolve(any())).thenThrow(new InvalidPlayerSessionException());
        mvc.perform(post("/api/game/start")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/game/start")).andExpect(status().isMethodNotAllowed());
        verifyNoInteractions(game);
    }
}
