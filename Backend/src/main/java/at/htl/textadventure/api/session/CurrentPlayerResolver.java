package at.htl.textadventure.api.session;

import at.htl.textadventure.application.session.InvalidPlayerSessionException;
import at.htl.textadventure.application.session.PlayerSessionService;
import at.htl.textadventure.application.session.PlayerSessionHandle;
import at.htl.textadventure.application.session.StoredPlayerSession;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

import java.util.Collections;
import org.slf4j.MDC;

/** Reusable boundary for command/view HTTP requests and future server-push authentication. */
@Component
public class CurrentPlayerResolver {
    private final PlayerSessionService sessions;

    public CurrentPlayerResolver(PlayerSessionService sessions) {
        this.sessions = sessions;
    }

    public StoredPlayerSession resolve(HttpServletRequest request) {
        var session = sessions.authenticate(bearerToken(request));
        identify(session.player().id());
        return session;
    }

    public void revoke(HttpServletRequest request) {
        sessions.revoke(bearerToken(request));
    }

    public PlayerSessionHandle resolveHandle(HttpServletRequest request) {
        var handle = sessions.openHandle(bearerToken(request));
        identify(handle.playerId());
        return handle;
    }

    private void identify(java.util.UUID playerId) {
        if (MDC.get("requestId") != null) MDC.put("playerId", playerId.toString());
    }

    private String bearerToken(HttpServletRequest request) {
        var headers = Collections.list(request.getHeaders("Authorization"));
        if (headers.size() != 1) {
            throw new InvalidPlayerSessionException();
        }
        String header = headers.getFirst();
        // Scheme names are case-insensitive; comma-joined or ambiguous credentials are rejected.
        if (header.length() != 50 || !header.regionMatches(true, 0, "Bearer ", 0, 7)) {
            throw new InvalidPlayerSessionException();
        }
        return header.substring(7);
    }
}
