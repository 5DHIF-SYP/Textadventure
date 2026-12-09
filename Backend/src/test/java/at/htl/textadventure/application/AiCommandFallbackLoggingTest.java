package at.htl.textadventure.application;

import at.htl.textadventure.ai.*;
import at.htl.textadventure.application.game.GameRuntime;
import at.htl.textadventure.domain.player.PlayerIdentity;
import at.htl.textadventure.logging.RecordedLogs;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class AiCommandFallbackLoggingTest {
    @Test void unexpectedInterpreterFailureIsDiagnosedWithoutChangingUnavailableFallback() {
        AiClient client = (instructions, message) -> "unused";
        var contexts = mock(AiContextService.class);
        var runtime = mock(GameRuntime.class);
        var player = new PlayerIdentity(UUID.randomUUID(), "PRIVATE_NAME");
        var context = mock(InterpretationContext.class);
        var snapshot = new AiContextService.Snapshot("world", 0, context);
        when(contexts.capture(player, runtime)).thenReturn(Optional.of(snapshot));
        CommandInterpreter interpreter = (text, visible) -> { throw new IllegalStateException("PRIVATE_ERROR_BODY"); };
        var fallback = new AiCommandFallback(client, interpreter, contexts);
        try (var logs = new RecordedLogs()) {
            assertThat(fallback.interpret(player, "PRIVATE_INPUT", runtime).orElseThrow().result())
                    .isInstanceOf(InterpretationResult.Unavailable.class);
            assertThat(logs.text()).contains("ai.fallback_failed", "IllegalStateException", "AiCommandFallbackLoggingTest.java")
                    .doesNotContain("PRIVATE_ERROR_BODY", "PRIVATE_NAME", "PRIVATE_INPUT");
        }
    }
}
