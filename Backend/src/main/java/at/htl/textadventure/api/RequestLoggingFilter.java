package at.htl.textadventure.api;

import at.htl.textadventure.logging.LogContext;
import at.htl.textadventure.logging.SafeLog;
import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** Access diagnostics for synchronous requests and the complete async/SSE lifecycle. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestLoggingFilter extends OncePerRequestFilter {
    public static final String REQUEST_ID_HEADER = "X-Request-ID";
    private static final Logger LOG = LoggerFactory.getLogger(RequestLoggingFilter.class);
    private static final Set<String> METHODS = Set.of("GET", "POST", "PUT", "PATCH", "DELETE", "HEAD", "OPTIONS", "TRACE");

    @Override protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                              FilterChain chain) throws ServletException, IOException {
        // Never trust a client-supplied ID or include raw URLs, queries, headers or bodies.
        String requestId = UUID.randomUUID().toString();
        response.setHeader(REQUEST_ID_HEADER, requestId);
        long start = System.nanoTime();
        String method = METHODS.contains(request.getMethod()) ? request.getMethod() : "OTHER";
        try (var ignored = LogContext.restore(Map.of("requestId", requestId))) {
            LOG.debug("http.started method={}", method);
            try {
                chain.doFilter(request, response);
            } catch (IOException | ServletException | RuntimeException failure) {
                LOG.error("http.failed method={} route={} status=500 durationMs={}", method, route(request),
                        elapsed(start), SafeLog.exception(failure));
                throw failure;
            }
            if (request.isAsyncStarted()) {
                var listener = new Completion(request, response, method, start, LogContext.snapshot());
                try {
                    request.getAsyncContext().addListener(listener);
                    LOG.info("http.async_opened method={} route={} status={} durationMs={}",
                            method, route(request), response.getStatus(), elapsed(start));
                } catch (IllegalStateException alreadyComplete) {
                    listener.complete("completed", null);
                }
            } else {
                completed(request, response, method, start, "completed");
            }
        }
    }

    private static void completed(HttpServletRequest request, HttpServletResponse response,
                                  String method, long start, String outcome) {
        var level = response.getStatus() >= 500 ? org.slf4j.event.Level.ERROR
                : response.getStatus() >= 400 || !outcome.equals("completed") ? org.slf4j.event.Level.WARN
                : org.slf4j.event.Level.INFO;
        if ("/actuator/health".equals(route(request)) || "/actuator/health/{*path}".equals(route(request))) {
            if (response.getStatus() < 400) level = org.slf4j.event.Level.DEBUG;
        }
        LOG.atLevel(level).log("http.completed method={} route={} status={} outcome={} durationMs={}",
                method, route(request), response.getStatus(), outcome, elapsed(start));
    }

    private static String route(HttpServletRequest request) {
        Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        return pattern == null ? "unmapped" : pattern.toString();
    }

    private static long elapsed(long start) { return TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start); }

    private static final class Completion implements AsyncListener {
        private final HttpServletRequest request;
        private final HttpServletResponse response;
        private final String method;
        private final long start;
        private final Map<String, String> context;
        private final AtomicBoolean finished = new AtomicBoolean();

        private Completion(HttpServletRequest request, HttpServletResponse response, String method,
                           long start, Map<String, String> context) {
            this.request = request; this.response = response; this.method = method;
            this.start = start; this.context = context;
        }

        private void complete(String outcome, Throwable failure) {
            if (!finished.compareAndSet(false, true)) return;
            try (var ignored = LogContext.restore(context)) {
                if (failure != null) LOG.warn("http.async_failed", SafeLog.exception(failure));
                completed(request, response, method, start, outcome);
            }
        }

        @Override public void onComplete(AsyncEvent event) { complete("completed", null); }
        @Override public void onTimeout(AsyncEvent event) { complete("timeout", null); }
        @Override public void onError(AsyncEvent event) { complete("error", event.getThrowable()); }
        @Override public void onStartAsync(AsyncEvent event) { event.getAsyncContext().addListener(this); }
    }
}
