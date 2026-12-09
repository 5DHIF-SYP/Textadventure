package at.htl.textadventure.realtime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import java.util.Set;
import java.util.UUID;
import at.htl.textadventure.logging.SafeLog;
import at.htl.textadventure.logging.LogContext;

/** Publication boundary for future authoritative gameplay transactions; no production producer exists yet. */
@Component
public class AfterCommitNotificationPublisher {
    private static final Logger LOG = LoggerFactory.getLogger(AfterCommitNotificationPublisher.class);
    private final CommittedNotificationSink sink;

    public AfterCommitNotificationPublisher(CommittedNotificationSink sink) { this.sink = sink; }

    public UUID publishAfterCommit(Set<UUID> affectedPlayerIds) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()
                || !TransactionSynchronizationManager.isSynchronizationActive()
                || TransactionSynchronizationManager.isCurrentTransactionReadOnly()) {
            throw new IllegalStateException("State-change publication requires an active writable Spring transaction.");
        }
        var notification = new CommittedNotification(UUID.randomUUID(), affectedPlayerIds);
        var context = LogContext.snapshot();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            private boolean cancelled;

            @Override public void savepointRollback(Object savepoint) {
                // Conservative: any savepoint rollback cancels already registered notices, including
                // registrations made inside a nested scope. Reconnect resync repairs missed notices.
                cancelled = true;
            }

            @Override public void afterCommit() {
                if (!cancelled) {
                    try (var ignored = LogContext.restore(context)) {
                        sink.enqueue(notification);
                        LOG.debug("realtime.invalidation_queued notificationId={} audienceSize={}",
                                notification.notificationId(), notification.affectedPlayerIds().size());
                    }
                    catch (RuntimeException failure) {
                        // The database has committed. Never report a transport failure as a rolled-back action.
                        try (var ignored = LogContext.restore(context)) {
                            LOG.warn("realtime.invalidation_failed notificationId={} resyncRequired=true committed=true",
                                    notification.notificationId(), SafeLog.exception(failure));
                        }
                    }
                }
            }
        });
        return notification.notificationId();
    }
}
