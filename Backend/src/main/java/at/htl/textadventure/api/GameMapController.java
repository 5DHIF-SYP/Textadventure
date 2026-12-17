package at.htl.textadventure.api;

import at.htl.textadventure.application.GameMapService;
import at.htl.textadventure.api.dto.GameMapResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/game/map")
public class GameMapController {
    private final GameMapService maps;

    public GameMapController(GameMapService maps) {
        this.maps = maps;
    }

    @GetMapping
    public GameMapResponse map(@RequestParam String floor) {
        return maps.map(floor);
    }
}
