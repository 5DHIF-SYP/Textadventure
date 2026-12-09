package at.htl.textadventure.api.session;

import at.htl.textadventure.application.session.InvalidPlayerSessionException;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Locale;
import java.util.Map;

@RestControllerAdvice
public class SessionExceptionHandler {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(SessionExceptionHandler.class);
    private final MessageSource messages;

    public SessionExceptionHandler(MessageSource messages) {
        this.messages = messages;
    }

    @ExceptionHandler(InvalidPlayerSessionException.class)
    public ResponseEntity<Map<String, String>> invalidSession() {
        LOG.warn("session.rejected code=UNAUTHORIZED");
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(Map.of("message", messages.getMessage("session.invalid", null, Locale.ENGLISH)));
    }
}
