package at.htl.textadventure.application;

import at.htl.textadventure.application.game.GameBoundaryException;
import at.htl.textadventure.application.game.GameCommandResult;
import at.htl.textadventure.application.game.GameRuntime;
import at.htl.textadventure.application.game.GameViewProjector;
import at.htl.textadventure.command.CommandParser;
import at.htl.textadventure.command.CommandText;
import at.htl.textadventure.command.GameCommand;
import at.htl.textadventure.domain.player.PlayerIdentity;
import at.htl.textadventure.engine.EngineMessage;
import at.htl.textadventure.engine.EngineRequest;
import at.htl.textadventure.engine.EngineResult;
import at.htl.textadventure.engine.RejectionCode;
import at.htl.textadventure.persistence.PlayerStateRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

import static at.htl.textadventure.application.game.GameBoundaryException.Reason.*;

/**
 * Orchestrates the existing parser and real engine through a complete runtime adapter.
 * Never supplies empty/initial snapshots as a replacement for missing persistence.
 */
@Service
public class GameCommandService {

    private final MessageSource messages;
    private final ObjectProvider<GameRuntime> runtimes;
    private final PlayerStateRepository players;
    private final WorldTransactions transactions;
    private final GameViewProjector views;
    private final CommandParser parser = new CommandParser();
    private final ObjectProvider<GameplayActions> gameplay;

    public GameCommandService(MessageSource messages, ObjectProvider<GameRuntime> runtimes,
                              PlayerStateRepository players, WorldTransactions transactions, GameViewProjector views,
                              ObjectProvider<GameplayActions> gameplay) {
        this.messages = messages;
        this.runtimes = runtimes;
        this.players = players;
        this.transactions = transactions;
        this.views = views;
        this.gameplay = gameplay;
    }

    public GameCommandResult submit(PlayerIdentity player, String text) {
        if (!CommandText.isValid(text)) {
            throw new GameBoundaryException(INVALID_REQUEST);
        }
        try {
            GameRuntime runtime = runtimes.getIfAvailable();
            if (runtime == null) {
                throw new GameBoundaryException(UNAVAILABLE);
            }
            var command = parser.parse(text);
            if (command.isEmpty()) {
                return rejected(new EngineResult.Rejected(RejectionCode.UNKNOWN_COMMAND));
            }
            var reference = players.findById(player.id())
                    .orElseThrow(() -> new GameBoundaryException(PLAYER_NOT_READY));
            return transactions.inWorld(reference.worldKey(), world -> {
                // Re-read after the lock; the preliminary lookup was only for lock routing.
                var current = players.findById(player.id())
                        .orElseThrow(() -> new GameBoundaryException(PLAYER_NOT_READY));
                if (!world.worldKey().equals(current.worldKey())) {
                    throw new GameBoundaryException(CONFLICT);
                }
                var state = runtime.load(current);
                if (!state.player().tileKey().equals(current.currentTileKey())) {
                    throw new GameBoundaryException(WORLD_UNAVAILABLE);
                }
                var engine = runtime.engineFor(world.worldKey());
                var result = engine.execute(new EngineRequest(state, command.orElseThrow()));
                if (result instanceof EngineResult.Rejected rejection) {
                    return rejected(rejection);
                }
                var accepted = (EngineResult.Accepted) result;
                var updated = accepted.updatedState();
                if (!updated.equals(state)) {
                    runtime.save(current, state, updated);
                }
                var view = engine.view(updated).orElseThrow(() -> new GameBoundaryException(WORLD_UNAVAILABLE));
                var projected = runtime.enrich(views.fromEngine(world.worldKey(), updated.player().tileKey(), view), current, updated);
                var actions = gameplay.getIfAvailable();
                var presentation = actions == null ? new GameplayActions.Presentation(null, accepted.messages())
                        : actions.accepted(current, command.orElseThrow(), state, updated, accepted.messages(), projected);
                return new GameCommandResult(GameCommandResult.Outcome.OK, render(presentation.messages()), null,
                        projected, presentation.details(),
                        command.orElseThrow() instanceof GameCommand.Inventory ? engine.inventory(updated) : null);
            });
        } catch (RuntimeException failure) {
            throw GameBoundaryException.from(failure);
        }
    }

    private GameCommandResult rejected(EngineResult.Rejected rejection) {
        return new GameCommandResult(GameCommandResult.Outcome.REJECTED, render(rejection.messages()), rejection.code(), null);
    }

    private String render(List<EngineMessage> lines) {
        return lines.stream().map(line -> messages.getMessage(line.key(), line.args().toArray(), Locale.ENGLISH))
                .collect(Collectors.joining("\n"));
    }
}
