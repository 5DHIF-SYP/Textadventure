package at.htl.textadventure.realtime;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.transaction.support.*;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

/** E10-04/E13-08: real Spring transaction synchronization, with test-only manager/notifications. */
class AfterCommitNotificationPublisherTest {
    private final List<CommittedNotification> delivered = new ArrayList<>();
    private final AfterCommitNotificationPublisher publisher = new AfterCommitNotificationPublisher(delivered::add);
    private final FixtureTransactionManager manager = new FixtureTransactionManager();
    private final TransactionTemplate transaction = new TransactionTemplate(manager);
    private final UUID player = UUID.randomUUID();

    @Test void successfulCommitPublishesOnlyAfterCommitAndCopiesTheAudience() {
        Set<UUID> audience = new HashSet<>(Set.of(player));
        UUID id = transaction.execute(status -> {
            var notificationId = publisher.publishAfterCommit(audience);
            audience.clear();
            assertThat(delivered).isEmpty(); return notificationId;
        });
        assertThat(delivered).containsExactly(new CommittedNotification(id, Set.of(player)));
        assertThat(manager.commits).isEqualTo(1);
    }
    @Test void rollbackAndRollbackOnlyPublishNothing() {
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
            publisher.publishAfterCommit(Set.of(player)); throw new IllegalArgumentException("test-only rejection");
        })).isInstanceOf(IllegalArgumentException.class);
        transaction.executeWithoutResult(status -> { publisher.publishAfterCommit(Set.of(player)); status.setRollbackOnly(); });
        assertThat(delivered).isEmpty(); assertThat(manager.rollbacks).isEqualTo(2);
    }
    @Test void failedCommitNeverPublishes() {
        manager.failCommit = true;
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> publisher.publishAfterCommit(Set.of(player))))
                .isInstanceOf(TransactionSystemException.class);
        assertThat(delivered).isEmpty();
    }
    @Test void publicationRequiresAWritableTransactionAndValidAudience() {
        assertThatThrownBy(() -> publisher.publishAfterCommit(Set.of(player))).isInstanceOf(IllegalStateException.class);
        transaction.setReadOnly(true);
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> publisher.publishAfterCommit(Set.of(player))))
                .isInstanceOf(IllegalStateException.class);
        transaction.setReadOnly(false);
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> publisher.publishAfterCommit(Set.of())))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(delivered).isEmpty();
    }
    @Test void savepointRollbackConservativelyCancelsPreviouslyRegisteredNotices() {
        transaction.executeWithoutResult(status -> {
            publisher.publishAfterCommit(Set.of(player));
            // Exercise Spring 6.2's callback used for nested/programmatic savepoint rollback.
            TransactionSynchronizationManager.getSynchronizations().forEach(sync -> sync.savepointRollback(new Object()));
        });
        assertThat(manager.commits).isEqualTo(1); assertThat(delivered).isEmpty();
    }
    @Test void transportFailureDoesNotMisreportAnAlreadyCommittedTransaction() {
        var failing = new AfterCommitNotificationPublisher(notification -> { throw new IllegalStateException("fixture overload"); });
        try (var logs = new at.htl.textadventure.logging.RecordedLogs()) {
            assertThatCode(() -> transaction.executeWithoutResult(status -> failing.publishAfterCommit(Set.of(player)))).doesNotThrowAnyException();
            assertThat(logs.text()).contains("realtime.invalidation_failed notificationId=", "committed=true", "IllegalStateException")
                    .doesNotContain("fixture overload");
        }
        assertThat(manager.commits).isEqualTo(1);
    }
    static class FixtureTransactionManager extends AbstractPlatformTransactionManager {
        int commits; int rollbacks; boolean failCommit;
        protected Object doGetTransaction() { return new Object(); }
        protected void doBegin(Object transaction, TransactionDefinition definition) { }
        protected void doCommit(DefaultTransactionStatus status) {
            if (failCommit) throw new TransactionSystemException("test-only commit failure");
            commits++;
        }
        protected void doRollback(DefaultTransactionStatus status) { rollbacks++; }
    }
}
