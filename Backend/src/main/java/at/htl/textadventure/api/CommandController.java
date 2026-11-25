package at.htl.textadventure.api;

import at.htl.textadventure.api.dto.CommandRequest;
import at.htl.textadventure.api.dto.CommandResponse;
import at.htl.textadventure.api.session.CurrentPlayerResolver;
import at.htl.textadventure.application.GameCommandOutcome;
import at.htl.textadventure.application.GameCommandService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Locale;

@RestController
@RequestMapping({"/api/game/commands", "/api/commands"})
public class CommandController {

    private final GameCommandService gameCommandService;
    private final MessageSource messages;
    private final CurrentPlayerResolver currentPlayer;

    public CommandController(GameCommandService gameCommandService, MessageSource messages, CurrentPlayerResolver currentPlayer) {
        this.gameCommandService = gameCommandService;
        this.messages = messages;
        this.currentPlayer = currentPlayer;
    }

    @PostMapping
    public ResponseEntity<CommandResponse> submit(@Valid @RequestBody CommandRequest request, HttpServletRequest httpRequest) {
        var player = currentPlayer.resolve(httpRequest).player();
        return switch (gameCommandService.submit(player, request.text())) {
            case GameCommandOutcome.Accepted accepted -> ResponseEntity.ok(
                    new CommandResponse.Accepted(
                            accepted.message(), accepted.view(), accepted.details(), accepted.inventory()));
            case GameCommandOutcome.Rejected rejected -> ResponseEntity.ok(
                    new CommandResponse.Rejected(rejected.code().name(), rejected.message()));
            case GameCommandOutcome.Unavailable unavailable -> ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED)
                    .body(new CommandResponse.Rejected("COMMANDS_UNAVAILABLE", unavailable.message()));
        };
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<CommandResponse> invalidRequest() {
        String message = messages.getMessage("command.invalid", null, Locale.ENGLISH);
        return ResponseEntity.badRequest().body(new CommandResponse.Rejected("INVALID_REQUEST", message));
    }
}
