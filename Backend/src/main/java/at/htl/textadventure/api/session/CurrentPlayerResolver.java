package at.htl.textadventure.api.session;

import at.htl.textadventure.application.session.InvalidPlayerSessionException;
import at.htl.textadventure.application.session.PlayerSessionService;
import at.htl.textadventure.application.session.PlayerSessionHandle;
import at.htl.textadventure.application.session.StoredPlayerSession;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

import java.util.Collections;

/** Reusable boundary for command/view HTTP requests and future server-push authentication. */
@Component
public class CurrentPlayerResolver {
    private final PlayerSessionService sessions;

    public CurrentPlayerResolver(PlayerSessionService sessions) {
        this.sessions = sessions;
    }

    public StoredPlayerSession resolve(HttpServletRequest request) {
        return sessions.authenticate(bearerToken(request));
    }

    public void revoke(HttpServletRequest request) {
        sessions.revoke(bearerToken(request));
    }

    public PlayerSessionHandle resolveHandle(HttpServletRequest request) {
        return sessions.openHandle(bearerToken(request));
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
