package at.htl.textadventure.application;

import at.htl.textadventure.domain.player.PlayerIdentity;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Service;

import java.util.Locale;

/**
 * Application entry point between the HTTP API and the future game engine.
 * Receives raw player text; interpretation and execution are not implemented yet.
 */
@Service
public class GameCommandService {

    private final MessageSource messages;

    public GameCommandService(MessageSource messages) {
        this.messages = messages;
    }

    public GameCommandOutcome submit(PlayerIdentity player, String text) {
        // Future parser/engine orchestration belongs here, behind the HTTP boundary.
        return new GameCommandOutcome.Unavailable(messages.getMessage("command.unavailable", null, Locale.ENGLISH));
    }
}
