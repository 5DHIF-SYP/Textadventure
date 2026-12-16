package at.htl.textadventure.api;

import at.htl.textadventure.api.dto.DebugLocationResponse;
import at.htl.textadventure.api.session.CurrentPlayerResolver;
import at.htl.textadventure.application.DebugLocationService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Returns only the requesting player's own position; identity comes from the bearer session. */
@RestController
@RequestMapping("/api/debug/location")
public class DebugLocationController {
    private final CurrentPlayerResolver currentPlayer;
    private final DebugLocationService locations;

    public DebugLocationController(CurrentPlayerResolver currentPlayer, DebugLocationService locations) {
        this.currentPlayer = currentPlayer;
        this.locations = locations;
    }

    @GetMapping
    public DebugLocationResponse location(HttpServletRequest request) {
        return DebugLocationResponse.from(locations.location(currentPlayer.resolve(request).player()));
    }
}
