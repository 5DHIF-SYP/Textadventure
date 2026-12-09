package at.htl.textadventure.api;

import at.htl.textadventure.logging.LogContext;
import at.htl.textadventure.logging.RecordedLogs;
import ch.qos.logback.classic.Level;
import jakarta.servlet.AsyncEvent;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockAsyncContext;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.HandlerMapping;
import org.slf4j.MDC;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

class RequestLoggingFilterTest {
    private final RequestLoggingFilter filter = new RequestLoggingFilter();
    @AfterEach void clear() { MDC.clear(); }

    @Test void generatesTrustedIdAndLogsOnlyMappedRouteStatusAndTiming() throws Exception {
        var request = new MockHttpServletRequest("POST", "/api/commands/private-path");
        request.setQueryString("token=private-query");
        request.addHeader("Authorization", "Bearer private-header");
        request.addHeader("X-Request-ID", "forged-request-id");
        var response = new MockHttpServletResponse();
        MDC.put("outside", "preserved");
        try (var logs = new RecordedLogs()) {
            filter.doFilter(request, response, (req, res) -> {
                request.setAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, "/api/commands");
                assertThat(MDC.get("outside")).isNull();
                response.setStatus(400);
            });
            String id = response.getHeader("X-Request-ID");
            assertThat(UUID.fromString(id)).isNotNull();
            assertThat(logs.events("http.completed")).singleElement().satisfies(event -> {
                assertThat(event.getLevel()).isEqualTo(Level.WARN);
                assertThat(event.getMDCPropertyMap()).containsEntry("requestId", id);
            });
            assertThat(logs.text()).contains("route=/api/commands status=400", "durationMs=")
                    .doesNotContain("private-path", "private-query", "private-header", "forged-request-id");
        }
        assertThat(LogContext.snapshot()).isEqualTo(Map.of("outside", "preserved"));
    }

    @Test void logsUnexpectedFailureWithoutChangingOrLeakingIt() {
        var failure = new ServletException("password=private-error");
        try (var logs = new RecordedLogs()) {
            assertThatThrownBy(() -> filter.doFilter(new MockHttpServletRequest("GET", "/private-path"),
                    new MockHttpServletResponse(), (req, res) -> { throw failure; })).isSameAs(failure);
            assertThat(logs.text()).contains("http.failed", "status=500", "ServletException", "RequestLoggingFilterTest.java")
                    .doesNotContain("private-error", "private-path");
        }
        assertThat(LogContext.snapshot()).isEmpty();
    }

    @Test void asyncCompletionRestoresRequestContextAndLogsOnlyOnce() throws Exception {
        var request = new MockHttpServletRequest("GET", "/api/realtime");
        request.setAsyncSupported(true);
        var response = new MockHttpServletResponse();
        try (var logs = new RecordedLogs()) {
            filter.doFilter(request, response, (req, res) -> {
                request.setAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE, "/api/realtime");
                MDC.put("playerId", UUID.randomUUID().toString());
                request.startAsync(request, response);
            });
            assertThat(logs.events("http.async_opened")).hasSize(1);
            assertThat(logs.events("http.completed")).isEmpty();
            assertThat(LogContext.snapshot()).isEmpty();
            MDC.put("requestId", "another-request");
            var async = (MockAsyncContext) request.getAsyncContext();
            var listener = async.getListeners().getFirst();
            listener.onTimeout(new AsyncEvent(async));
            listener.onComplete(new AsyncEvent(async));
            assertThat(logs.events("http.completed")).singleElement().satisfies(event -> {
                assertThat(event.getFormattedMessage()).contains("outcome=timeout");
                assertThat(event.getMDCPropertyMap()).containsEntry("requestId", response.getHeader("X-Request-ID"));
                assertThat(event.getMDCPropertyMap()).containsKey("playerId");
            });
            assertThat(MDC.get("requestId")).isEqualTo("another-request");
            assertThat(MDC.get("playerId")).isNull();
        }
    }
}
