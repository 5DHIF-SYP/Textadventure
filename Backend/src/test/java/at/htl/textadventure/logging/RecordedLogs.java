package at.htl.textadventure.logging;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.read.ListAppender;
import org.slf4j.LoggerFactory;

import java.util.List;

/** Capture MDC at emission time, before scopes restore the worker thread. */
public final class RecordedLogs extends ListAppender<ILoggingEvent> implements AutoCloseable {
    private final Logger logger = (Logger) LoggerFactory.getLogger("at.htl.textadventure");
    private final Level previous = logger.getLevel();

    public RecordedLogs() { logger.setLevel(Level.DEBUG); start(); logger.addAppender(this); }

    @Override protected void append(ILoggingEvent event) {
        event.prepareForDeferredProcessing();
        super.append(event);
    }

    public List<ILoggingEvent> events(String prefix) {
        return list.stream().filter(event -> event.getFormattedMessage().startsWith(prefix)).toList();
    }

    public String text() {
        return list.stream().map(event -> event.getFormattedMessage() + " "
                + (event.getThrowableProxy() == null ? "" : ThrowableProxyUtil.asString(event.getThrowableProxy())))
                .collect(java.util.stream.Collectors.joining("\n"));
    }

    @Override public void close() { logger.detachAppender(this); logger.setLevel(previous); stop(); }
}
