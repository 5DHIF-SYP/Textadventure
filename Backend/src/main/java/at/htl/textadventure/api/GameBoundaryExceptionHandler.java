package at.htl.textadventure.api;

import at.htl.textadventure.api.dto.CommandResponse;
import at.htl.textadventure.application.game.GameBoundaryException;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Locale;
import at.htl.textadventure.logging.SafeLog;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@RestControllerAdvice(assignableTypes = {CommandController.class, GameViewController.class, GameStartController.class,
        DebugLocationController.class})
public class GameBoundaryExceptionHandler {
    private static final Logger LOG = LoggerFactory.getLogger(GameBoundaryExceptionHandler.class);
    private final MessageSource messages;

    public GameBoundaryExceptionHandler(MessageSource messages) {
        this.messages = messages;
    }

    @ExceptionHandler(GameBoundaryException.class)
    public ResponseEntity<CommandResponse> handle(GameBoundaryException failure) {
        HttpStatus status = switch (failure.reason()) {
            case INVALID_REQUEST -> HttpStatus.BAD_REQUEST;
            case UNAVAILABLE -> HttpStatus.NOT_IMPLEMENTED;
            case PLAYER_NOT_READY, CONFLICT -> HttpStatus.CONFLICT;
            case WORLD_UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
            case INTERNAL_ERROR -> HttpStatus.INTERNAL_SERVER_ERROR;
        };
        if (failure.reason() == GameBoundaryException.Reason.INTERNAL_ERROR
                || failure.reason() == GameBoundaryException.Reason.WORLD_UNAVAILABLE) {
            LOG.error("game.request_failed code={} status={}", failure.reason(), status.value(), SafeLog.exception(failure));
        } else {
            LOG.warn("game.request_rejected code={} status={}", failure.reason(), status.value());
        }
        String key = failure.reason() == GameBoundaryException.Reason.UNAVAILABLE ? "command.unavailable"
                : "game.error." + failure.reason().name().toLowerCase(Locale.ROOT);
        return ResponseEntity.status(status).body(CommandResponse.error(failure.reason().name(),
                messages.getMessage(key, null, Locale.ENGLISH)));
    }
}
