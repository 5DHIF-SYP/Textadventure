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
import at.htl.textadventure.ai.InterpretationResult;
import at.htl.textadventure.persistence.PlayerStateRepository;
import at.htl.textadventure.logging.LogContext;
import at.htl.textadventure.logging.SafeLog;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
    private static final Logger LOG = LoggerFactory.getLogger(GameCommandService.class);

    private final MessageSource messages;
    private final ObjectProvider<GameRuntime> runtimes;
    private final PlayerStateRepository players;
    private final WorldTransactions transactions;
    private final GameViewProjector views;
    private final CommandParser parser = new CommandParser();
    private final ObjectProvider<GameplayActions> gameplay;
    private final ObjectProvider<AiCommandFallback> ai;

    public GameCommandService(MessageSource messages, ObjectProvider<GameRuntime> runtimes,
                              PlayerStateRepository players, WorldTransactions transactions, GameViewProjector views,
                              ObjectProvider<GameplayActions> gameplay, ObjectProvider<AiCommandFallback> ai) {
        this.messages = messages;
        this.runtimes = runtimes;
        this.players = players;
        this.transactions = transactions;
        this.views = views;
        this.gameplay = gameplay;
        this.ai = ai;
    }

    public GameCommandResult submit(PlayerIdentity player, String text) {
        long start = System.nanoTime();
        try (var ignored = LogContext.command(player.id())) {
            LOG.info("command.started input=\"{}\"", CommandText.isValid(text) ? SafeLog.input(text) : "[INVALID INPUT]");
            try {
                var result = execute(player, text);
                LOG.info("command.completed outcome={} code={} durationMs={}", result.outcome(),
                        result.code() == null ? "NONE" : result.code(), elapsed(start));
                return result;
            } catch (RuntimeException failure) {
                var boundary = GameBoundaryException.from(failure);
                if (boundary.reason() == INTERNAL_ERROR || boundary.reason() == WORLD_UNAVAILABLE) {
                    LOG.error("command.failed code={} durationMs={}", boundary.reason(), elapsed(start), SafeLog.exception(failure));
                } else {
                    LOG.warn("command.failed code={} durationMs={}", boundary.reason(), elapsed(start));
                }
                throw boundary;
            }
        }
    }

    private static long elapsed(long start) {
        return java.util.concurrent.TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start);
    }

    private GameCommandResult execute(PlayerIdentity player, String text) {
        if (!CommandText.isValid(text)) {
            throw new GameBoundaryException(INVALID_REQUEST);
        }
        try {
            GameRuntime runtime = runtimes.getIfAvailable();
            if (runtime == null) {
                throw new GameBoundaryException(UNAVAILABLE);
            }
            var command = parser.parse(text);
            command.ifPresent(action -> LOG.info("command.parsed source=parser action={}", SafeLog.input(action.toString())));
            AiContextService.Snapshot interpretedContext = null;
            if (command.isEmpty()) {
                var fallback=ai.getIfAvailable();
                var proposal=fallback==null ? java.util.Optional.<AiCommandFallback.Proposal>empty()
                        : fallback.interpret(player,text,runtime);
                if(proposal.isEmpty()) return rejected(new EngineResult.Rejected(RejectionCode.UNKNOWN_COMMAND));
                switch(proposal.get().result()) {
                    case InterpretationResult.Unavailable ignored -> {
                        return rejected(new EngineResult.Rejected(RejectionCode.AI_UNAVAILABLE));
                    }
                    case InterpretationResult.Unclear unclear -> {
                        return unclear.question().map(question -> new GameCommandResult(GameCommandResult.Outcome.REJECTED,
                                question,RejectionCode.UNKNOWN_COMMAND,null))
                                .orElseGet(() -> rejected(new EngineResult.Rejected(RejectionCode.UNKNOWN_COMMAND)));
                    }
                    case InterpretationResult.Recognized recognized -> {
                        command=java.util.Optional.of(recognized.command());
                        LOG.info("command.parsed source=ai action={}", SafeLog.input(recognized.command().toString()));
                    }
                }
                interpretedContext=proposal.get().snapshot();
            }
            final GameCommand action=command.orElseThrow();
            final AiContextService.Snapshot snapshot=interpretedContext;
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
                if(snapshot!=null && (!snapshot.worldKey().equals(current.worldKey()) || snapshot.playerVersion()!=current.version()
                        || !runtime.interpretationContext(current,state).filter(snapshot.context()::equals).isPresent()))
                    throw new GameBoundaryException(CONFLICT);
                var engine = runtime.engineFor(world.worldKey());
                var result = engine.execute(new EngineRequest(state, action));
                if (result instanceof EngineResult.Rejected rejection) {
                    return rejected(rejection);
                }
                var accepted = (EngineResult.Accepted) result;
                var updated = accepted.updatedState();
                if (!updated.equals(state)) {
                    runtime.save(current, state, updated);
                    LOG.debug("command.state_saved pendingCommit=true");
                }
                var view = engine.view(updated).orElseThrow(() -> new GameBoundaryException(WORLD_UNAVAILABLE));
                var projected = runtime.enrich(views.fromEngine(world.worldKey(), updated.player().tileKey(), view), current, updated);
                var actions = gameplay.getIfAvailable();
                var presentation = actions == null ? new GameplayActions.Presentation(null, accepted.messages())
                        : actions.accepted(current, action, state, updated, accepted.messages(), projected);
                return new GameCommandResult(GameCommandResult.Outcome.OK, render(presentation.messages()), null,
                        projected, presentation.details(),
                        action instanceof GameCommand.Inventory ? engine.inventory(updated) : null);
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
