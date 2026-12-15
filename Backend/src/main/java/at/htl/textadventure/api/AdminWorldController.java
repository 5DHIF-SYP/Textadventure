package at.htl.textadventure.api;

import at.htl.textadventure.api.session.CurrentPlayerResolver;
import at.htl.textadventure.application.AdminWorldService;
import at.htl.textadventure.worlddefinition.importer.ContentValidationException;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.LoggerFactory;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/admin/world")
public class AdminWorldController {
    private final CurrentPlayerResolver players;
    private final AdminWorldService world;

    public AdminWorldController(CurrentPlayerResolver players, AdminWorldService world) {
        this.players = players;
        this.world = world;
    }

    @PostMapping("/reload")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reload(HttpServletRequest request) {
        refresh(request, false, null);
    }

    @PostMapping("/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reset(HttpServletRequest request, @RequestBody(required = false) ResetRequest body) {
        refresh(request, true, body == null ? null : body.confirmation());
    }

    private void refresh(HttpServletRequest request, boolean reset, String confirmation) {
        var handle = players.resolveHandle(request);
        world.refresh(handle, reset, confirmation);
        LoggerFactory.getLogger(getClass()).info("admin.world_refresh_completed reset={} playerId={}", reset, handle.playerId());
    }

    @ExceptionHandler(ContentValidationException.class)
    @ResponseStatus(HttpStatus.UNPROCESSABLE_ENTITY)
    public Map<String, String> invalidContent() {
        return Map.of("message", "The world content could not be imported.");
    }

    @ExceptionHandler(PessimisticLockingFailureException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    public Map<String, String> databaseBusy() {
        return Map.of("message", "The world is busy. Try again.");
    }

    public record ResetRequest(String confirmation) { }
}
