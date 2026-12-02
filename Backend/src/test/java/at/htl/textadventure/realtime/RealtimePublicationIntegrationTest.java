package at.htl.textadventure.realtime;

import at.htl.textadventure.TextadventureApplication;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import javax.sql.DataSource;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

/** E10-04/E13-08: production transaction manager, real PostgreSQL, test-only changes/audience. */
@Testcontainers
@SpringBootTest(classes = {TextadventureApplication.class, RealtimePublicationIntegrationTest.Fixture.class},
        webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {"logging.level.root=WARN", "debug=false"})
class RealtimePublicationIntegrationTest {
    @Container static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    @DynamicPropertySource static void database(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        properties.add("spring.datasource.username", POSTGRES::getUsername);
        properties.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Fixture {
        @Bean @Primary RecordingSink recordingSink(DataSource dataSource) { return new RecordingSink(dataSource); }
    }

    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager manager;
    @Autowired AfterCommitNotificationPublisher publisher;
    @Autowired RecordingSink sink;
    private TransactionTemplate transaction;
    private final UUID player = UUID.randomUUID();

    @BeforeEach void prepare() {
        // Only a disposable test database is changed; no production migration or gameplay producer.
        jdbc.execute("CREATE TABLE IF NOT EXISTS realtime_test_change (id integer PRIMARY KEY, marker integer, "
                + "CONSTRAINT realtime_test_marker UNIQUE (marker) DEFERRABLE INITIALLY DEFERRED)");
        jdbc.update("DELETE FROM realtime_test_change");
        sink.notifications.clear(); sink.visibleRows.clear();
        transaction = new TransactionTemplate(manager);
    }

    @Test void successfulCommitIsVisibleOnAnIndependentConnectionBeforePublication() {
        UUID notification = transaction.execute(status -> {
            jdbc.update("INSERT INTO realtime_test_change VALUES (1, 1)");
            var id = publisher.publishAfterCommit(Set.of(player));
            assertThat(sink.notifications).isEmpty();
            return id;
        });
        assertThat(sink.notifications).containsExactly(new CommittedNotification(notification, Set.of(player)));
        assertThat(sink.visibleRows).containsExactly(1L);
    }

    @Test void exceptionAndRollbackOnlyProduceNeitherRowsNorNotifications() {
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
            jdbc.update("INSERT INTO realtime_test_change VALUES (1, 1)");
            publisher.publishAfterCommit(Set.of(player));
            throw new IllegalStateException("test-only rollback");
        })).isInstanceOf(IllegalStateException.class);
        transaction.executeWithoutResult(status -> {
            jdbc.update("INSERT INTO realtime_test_change VALUES (2, 2)");
            publisher.publishAfterCommit(Set.of(player)); status.setRollbackOnly();
        });
        assertThat(rows()).isZero(); assertThat(sink.notifications).isEmpty();
    }

    @Test void deferredConstraintFailureAtCommitDoesNotPublish() {
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
            jdbc.update("INSERT INTO realtime_test_change VALUES (1, 7), (2, 7)");
            publisher.publishAfterCommit(Set.of(player));
        })).isInstanceOf(RuntimeException.class);
        assertThat(rows()).isZero(); assertThat(sink.notifications).isEmpty();
    }

    @Test void programmaticSavepointRollbackCancelsItsNoticeEvenWhenOuterTransactionCommits() {
        transaction.executeWithoutResult(status -> {
            jdbc.update("INSERT INTO realtime_test_change VALUES (1, 1)");
            var savepoint = status.createSavepoint();
            jdbc.update("INSERT INTO realtime_test_change VALUES (2, 2)");
            publisher.publishAfterCommit(Set.of(player));
            status.rollbackToSavepoint(savepoint); status.releaseSavepoint(savepoint);
        });
        assertThat(rows()).isEqualTo(1); assertThat(sink.notifications).isEmpty();
    }

    @Test void nestedRollbackCancelsRegisteredNoticesConservatively() {
        var nested = new TransactionTemplate(manager);
        nested.setPropagationBehavior(TransactionDefinition.PROPAGATION_NESTED);
        transaction.executeWithoutResult(status -> {
            jdbc.update("INSERT INTO realtime_test_change VALUES (1, 1)");
            publisher.publishAfterCommit(Set.of(player)); // Also cancelled: documented conservative policy.
            nested.executeWithoutResult(inner -> {
                jdbc.update("INSERT INTO realtime_test_change VALUES (2, 2)");
                publisher.publishAfterCommit(Set.of(player)); inner.setRollbackOnly();
            });
        });
        assertThat(rows()).isEqualTo(1); assertThat(sink.notifications).isEmpty();
    }

    private long rows() { return jdbc.queryForObject("SELECT count(*) FROM realtime_test_change", Long.class); }

    static class RecordingSink implements CommittedNotificationSink {
        final DataSource dataSource;
        final List<CommittedNotification> notifications = new ArrayList<>();
        final List<Long> visibleRows = new ArrayList<>();
        RecordingSink(DataSource dataSource) { this.dataSource = dataSource; }
        public void enqueue(CommittedNotification notification) {
            // Test fixture only: bypass DataSourceUtils to observe from a separate physical connection.
            try (var connection = dataSource.getConnection(); var statement = connection.createStatement();
                 var result = statement.executeQuery("SELECT count(*) FROM realtime_test_change")) {
                result.next(); visibleRows.add(result.getLong(1)); notifications.add(notification);
            } catch (SQLException failure) { throw new AssertionError(failure); }
        }
    }
}
