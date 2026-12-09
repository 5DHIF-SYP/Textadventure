package at.htl.textadventure.logging;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LogContextTest {
    @AfterEach void clear() { MDC.clear(); }

    @Test void nestedScopesKeepCorrelationAndRestoreContextOnFailure() {
        MDC.put("requestId", "request-one");
        UUID player = UUID.randomUUID();
        assertThatThrownBy(() -> {
            try (var ignored = LogContext.command(player)) {
                assertThat(MDC.get("requestId")).isEqualTo("request-one");
                assertThat(MDC.get("playerId")).isEqualTo(player.toString());
                assertThat(UUID.fromString(MDC.get("commandId"))).isNotNull();
                throw new IllegalStateException();
            }
        }).isInstanceOf(IllegalStateException.class);
        assertThat(LogContext.snapshot()).isEqualTo(Map.of("requestId", "request-one"));
    }

    @Test void reusedWorkerGetsOnlyExplicitContextAndDoesNotLeakItToNextTask() throws Exception {
        try (var pool = Executors.newSingleThreadExecutor()) {
            MDC.put("requestId", "request-two");
            var snapshot = LogContext.snapshot();
            assertThat(pool.submit(() -> {
                try (var ignored = LogContext.restore(snapshot)) { return MDC.get("requestId"); }
            }).get()).isEqualTo("request-two");
            assertThat(pool.submit(LogContext::snapshot).get()).isEmpty();
        }
    }
}
