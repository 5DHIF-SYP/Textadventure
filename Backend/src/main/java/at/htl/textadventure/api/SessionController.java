package at.htl.textadventure.api;

import at.htl.textadventure.api.dto.CreateSessionRequest;
import at.htl.textadventure.api.session.CurrentPlayerResolver;
import at.htl.textadventure.application.session.InvalidPlayerNameException;
import at.htl.textadventure.application.session.IssuedPlayerSession;
import at.htl.textadventure.application.session.PlayerSessionService;
import at.htl.textadventure.application.session.StoredPlayerSession;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/api/sessions")
public class SessionController {
    private final PlayerSessionService sessions;
    private final CurrentPlayerResolver currentPlayer;
    private final MessageSource messages;

    public SessionController(PlayerSessionService sessions, CurrentPlayerResolver currentPlayer, MessageSource messages) {
        this.sessions = sessions;
        this.currentPlayer = currentPlayer;
        this.messages = messages;
    }

    @PostMapping
    public ResponseEntity<IssuedPlayerSession> create(@RequestBody CreateSessionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(sessions.create(request.playerName()));
    }

    @GetMapping("/current")
    public StoredPlayerSession current(HttpServletRequest request) {
        return currentPlayer.resolve(request);
    }

    @DeleteMapping("/current")
    public ResponseEntity<Void> revoke(HttpServletRequest request) {
        currentPlayer.revoke(request);
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler({InvalidPlayerNameException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<Map<String, String>> invalidRequest() {
        return ResponseEntity.badRequest().body(Map.of("message",
                messages.getMessage("session.invalid-name", null, Locale.ENGLISH)));
    }
}
