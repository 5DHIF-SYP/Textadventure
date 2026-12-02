package at.htl.textadventure.api;

import at.htl.textadventure.api.session.CurrentPlayerResolver;
import at.htl.textadventure.application.GameStartService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class GameStartController {
    private final CurrentPlayerResolver players;
    private final GameStartService game;
    public GameStartController(CurrentPlayerResolver players,GameStartService game) { this.players=players; this.game=game; }
    @PostMapping("/api/game/start")
    public ResponseEntity<Void> start(HttpServletRequest request) {
        game.start(players.resolve(request).player());
        return ResponseEntity.noContent().build();
    }
}
