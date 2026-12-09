package at.htl.textadventure.logging;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;

import static org.assertj.core.api.Assertions.assertThat;

class SafeLogTest {
    @ParameterizedTest
    @ValueSource(strings = {"Bearer private-credential", "password=private-credential", "api_key: private-credential",
            "{\"apiKey\":\"private-credential\"}", "SPRING_DATASOURCE_PASSWORD='private-credential'",
            "Authorization: Bearer private-credential", "token=\"private-credential with spaces\""})
    void redactsCredentialValuesBeforeLogging(String input) {
        assertThat(SafeLog.input(input)).contains("[REDACTED]").doesNotContain("private-credential");
    }

    @Test void redactsUnlabelledOpaqueCredentials() {
        assertThat(SafeLog.input("use " + "a".repeat(43) + " sk-secretvalue")).isEqualTo("use [REDACTED] [REDACTED]");
    }

    @Test void preservesUsefulInputAndEscapesConsoleControlCharacters() {
        assertThat(SafeLog.input("look at the café 🗝")).isEqualTo("look at the café 🗝");
        assertThat(SafeLog.input("look\nFORGED\r\t\u001b[31m\u2028\u2029\u202e"))
                .isEqualTo("look\\nFORGED\\r\\t?[31m???");
        assertThat(SafeLog.input("say \"hi\" \\" )).isEqualTo("say \\\"hi\\\" \\\\");
    }

    @Test void boundsEscapedOutputAndHandlesMissingInput() {
        assertThat(SafeLog.input("\n".repeat(1000))).hasSize(1003).endsWith("...");
        assertThat(SafeLog.input(null)).isEmpty();
        assertThat(SafeLog.input("password=" + "x".repeat(2000))).isEqualTo("password=[REDACTED]");
    }

    @Test void logsSourceFramesAndCauseTypesWithoutExceptionMessages() {
        var cause = new IllegalArgumentException("password=private-credential; hidden SQL values");
        var failure = new IllegalStateException("Authorization: Bearer private-credential", cause);
        failure.addSuppressed(new UnsupportedOperationException("hidden game state"));
        try (var logs = new RecordedLogs()) {
            LoggerFactory.getLogger(SafeLogTest.class).error("test.failure", SafeLog.exception(failure));
            assertThat(logs.text()).contains("IllegalStateException", "IllegalArgumentException", "UnsupportedOperationException",
                    "SafeLogTest.java").doesNotContain("private-credential", "hidden SQL", "hidden game state");
        }
    }

    @Test void diagnosticCopiesHandleCauseCycles() {
        var first = new RuntimeException("secret first");
        var second = new RuntimeException("secret second", first);
        first.initCause(second);
        assertThat(SafeLog.exception(first).getCause().getCause()).isNull();
    }
}
