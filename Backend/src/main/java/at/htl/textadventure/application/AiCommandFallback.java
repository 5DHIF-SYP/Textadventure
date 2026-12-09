package at.htl.textadventure.application;

import at.htl.textadventure.ai.*;
import at.htl.textadventure.application.game.*;
import at.htl.textadventure.domain.player.PlayerIdentity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.util.Optional;

@Service
public class AiCommandFallback {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(AiCommandFallback.class);
    public record Proposal(AiContextService.Snapshot snapshot,InterpretationResult result) { }
    private final AiClient client;
    private final CommandInterpreter interpreter;
    private final AiContextService contexts;
    public AiCommandFallback(AiClient client,CommandInterpreter interpreter,AiContextService contexts) {
        this.client=client; this.interpreter=interpreter; this.contexts=contexts;
    }
    public Optional<Proposal> interpret(PlayerIdentity player,String text,GameRuntime runtime) {
        if(!client.isConfigured()) return Optional.empty();
        // Suspending an outer transaction would still retain its locks. Fail instead.
        if(TransactionSynchronizationManager.isActualTransactionActive())
            throw new GameBoundaryException(GameBoundaryException.Reason.CONFLICT);
        var snapshot=contexts.capture(player,runtime);
        return snapshot.map(value -> {
            try { return new Proposal(value,interpreter.interpret(text,value.context())); }
            catch(RuntimeException failure) {
                LOG.error("ai.fallback_failed", at.htl.textadventure.logging.SafeLog.exception(failure));
                return new Proposal(value,new InterpretationResult.Unavailable());
            }
        });
    }
}
