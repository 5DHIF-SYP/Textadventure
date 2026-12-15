package at.htl.textadventure.api;

import at.htl.textadventure.api.dto.CreateSessionRequest;
import at.htl.textadventure.api.dto.SchoolLoginRequest;
import at.htl.textadventure.api.session.CurrentPlayerResolver;
import at.htl.textadventure.application.session.InvalidPlayerNameException;
import at.htl.textadventure.application.session.IssuedPlayerSession;
import at.htl.textadventure.application.session.PlayerSessionService;
import at.htl.textadventure.application.session.SchoolDirectory;
import at.htl.textadventure.application.session.SessionLoginException;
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
    private final SchoolDirectory directory;

    public SessionController(PlayerSessionService sessions, CurrentPlayerResolver currentPlayer, MessageSource messages,
                             SchoolDirectory directory) {
        this.sessions = sessions;
        this.currentPlayer = currentPlayer;
        this.messages = messages;
        this.directory = directory;
    }

    @PostMapping
    public ResponseEntity<IssuedPlayerSession> create(@RequestBody CreateSessionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(sessions.create(request.playerName()));
    }

    @PostMapping("/school")
    public ResponseEntity<IssuedPlayerSession> signIn(@RequestBody SchoolLoginRequest request) {
        return ResponseEntity.ok(sessions.signIn(directory, request.username(), request.password(), request.playerName()));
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

    @ExceptionHandler(InvalidPlayerNameException.class)
    public ResponseEntity<Map<String, String>> invalidName() {
        return error(HttpStatus.BAD_REQUEST, "INVALID_PLAYER_NAME", "session.invalid-name");
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> invalidRequest(HttpServletRequest request) {
        if (request.getRequestURI().endsWith("/school")) {
            return error(HttpStatus.BAD_REQUEST, "INVALID_LOGIN_REQUEST", "session.invalid-login");
        }
        return invalidName();
    }

    @ExceptionHandler(SessionLoginException.class)
    public ResponseEntity<Map<String, String>> loginError(SessionLoginException exception) {
        var code = exception.reason().name();
        return switch (exception.reason()) {
            case INVALID_CREDENTIALS -> error(HttpStatus.UNAUTHORIZED, code, "session.invalid-credentials");
            case SCHOOL_LOGIN_UNAVAILABLE -> error(HttpStatus.SERVICE_UNAVAILABLE, code, "session.school-unavailable");
            case PLAYER_NAME_REQUIRED -> error(HttpStatus.CONFLICT, code, "session.name-required");
            case PLAYER_NAME_TAKEN -> error(HttpStatus.CONFLICT, code, "session.name-taken");
            case TOO_MANY_LOGIN_ATTEMPTS -> error(HttpStatus.TOO_MANY_REQUESTS, code, "session.login-busy");
        };
    }

    private ResponseEntity<Map<String, String>> error(HttpStatus status, String code, String messageKey) {
        return ResponseEntity.status(status).body(Map.of("code", code,
                "message", messages.getMessage(messageKey, null, Locale.ENGLISH)));
    }
}
