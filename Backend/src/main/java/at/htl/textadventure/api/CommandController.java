package at.htl.textadventure.api;

import at.htl.textadventure.api.dto.CommandRequest;
import at.htl.textadventure.api.dto.CommandResponse;
import at.htl.textadventure.application.GameCommandService;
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
@RequestMapping("/api/commands")
public class CommandController {

    private final GameCommandService gameCommandService;
    private final MessageSource messages;

    public CommandController(GameCommandService gameCommandService, MessageSource messages) {
        this.gameCommandService = gameCommandService;
        this.messages = messages;
    }

    @PostMapping
    public ResponseEntity<CommandResponse> submit(@Valid @RequestBody CommandRequest request) {
        String message = gameCommandService.submit(request.text());
        return ResponseEntity.status(HttpStatus.NOT_IMPLEMENTED).body(new CommandResponse(message));
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<CommandResponse> invalidRequest() {
        String message = messages.getMessage("command.invalid", null, Locale.ENGLISH);
        return ResponseEntity.badRequest().body(new CommandResponse(message));
    }
}
