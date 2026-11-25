package at.htl.textadventure.api;

import at.htl.textadventure.api.dto.GameViewResponse;
import at.htl.textadventure.api.session.CurrentPlayerResolver;
import at.htl.textadventure.application.GameViewService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/game/view")
public class GameViewController {
    private final CurrentPlayerResolver currentPlayer;
    private final GameViewService views;

    public GameViewController(CurrentPlayerResolver currentPlayer, GameViewService views) {
        this.currentPlayer = currentPlayer;
        this.views = views;
    }

    @GetMapping
    public GameViewResponse view(HttpServletRequest request) {
        return GameViewResponse.from(views.view(currentPlayer.resolve(request).player()));
    }
}
