package at.htl.textadventure.api;

import at.htl.textadventure.api.session.CurrentPlayerResolver;
import at.htl.textadventure.config.RealtimeProperties;
import at.htl.textadventure.realtime.RealtimeCapacityException;
import at.htl.textadventure.realtime.RealtimeClient;
import at.htl.textadventure.realtime.RealtimeEnvelope;
import at.htl.textadventure.realtime.RealtimeHub;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import java.io.IOException;
import java.util.Locale;
import java.util.Map;

@RestController
public class RealtimeController {
    private final CurrentPlayerResolver currentPlayer;
    private final RealtimeHub hub;
    private final RealtimeProperties properties;
    private final MessageSource messages;

    public RealtimeController(CurrentPlayerResolver currentPlayer, RealtimeHub hub, RealtimeProperties properties, MessageSource messages) {
        this.currentPlayer = currentPlayer; this.hub = hub; this.properties = properties; this.messages = messages;
    }

    @GetMapping(value = "/api/realtime", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> subscribe(HttpServletRequest request) {
        var handle = currentPlayer.resolveHandle(request);
        if (!"GET".equals(request.getMethod())) {
            return ResponseEntity.status(405).header(HttpHeaders.ALLOW, "GET").build();
        }
        if (!request.getParameterMap().isEmpty() || request.getContentLengthLong() > 0
                || request.getHeader("Transfer-Encoding") != null) { throw new InvalidSubscription(); }
        var emitter = new SseEmitter(properties.maxConnectionAge().toMillis());
        var streamId = hub.subscribe(handle, new RealtimeClient() {
            @Override public void send(RealtimeEnvelope envelope) throws IOException {
                emitter.send(SseEmitter.event().id(envelope.streamId() + ":" + envelope.sequence())
                        .name(envelope.type()).data(envelope, MediaType.APPLICATION_JSON));
            }
            @Override public void heartbeat() throws IOException { emitter.send(SseEmitter.event().comment("keepalive")); }
            @Override public void close() { emitter.complete(); }
        });
        emitter.onCompletion(() -> hub.unsubscribe(streamId));
        emitter.onTimeout(() -> hub.unsubscribe(streamId));
        emitter.onError(error -> hub.unsubscribe(streamId));
        return ResponseEntity.ok().contentType(MediaType.TEXT_EVENT_STREAM)
                .header(HttpHeaders.CACHE_CONTROL, "no-store").header("X-Accel-Buffering", "no").body(emitter);
    }

    @ExceptionHandler(InvalidSubscription.class)
    public ResponseEntity<Map<String, String>> invalidSubscription() { return error(400, "realtime.invalid"); }

    @ExceptionHandler(RealtimeCapacityException.class)
    public ResponseEntity<Map<String, String>> capacity() {
        return ResponseEntity.status(429).contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.CACHE_CONTROL, "no-store").header(HttpHeaders.RETRY_AFTER, "5")
                .body(Map.of("message", messages.getMessage("realtime.capacity", null, Locale.ENGLISH)));
    }

    private ResponseEntity<Map<String, String>> error(int status, String key) {
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(Map.of("message", messages.getMessage(key, null, Locale.ENGLISH)));
    }

    private static final class InvalidSubscription extends RuntimeException { }
}
