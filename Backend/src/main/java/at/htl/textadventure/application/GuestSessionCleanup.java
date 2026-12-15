package at.htl.textadventure.application;

import at.htl.textadventure.persistence.GameplayStore;
import at.htl.textadventure.realtime.AfterCommitNotificationPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;

@Service
public class GuestSessionCleanup {
    private final GameplayStore store;
    private final TransactionTemplate transactions;
    private final WorldTransactions worlds;
    private final Clock clock;
    private final AfterCommitNotificationPublisher notifications;

    public GuestSessionCleanup(GameplayStore store, TransactionTemplate transactions, WorldTransactions worlds,
                               Clock clock, AfterCommitNotificationPublisher notifications) {
        this.store = store;
        this.transactions = transactions;
        this.worlds = worlds;
        this.clock = clock;
        this.notifications = notifications;
    }

    @Scheduled(fixedDelay = 30_000, initialDelay = 30_000)
    public void cleanup() {
        var affected = transactions.execute(status -> store.retireGuests(clock.instant()));
        for (var world : affected) {
            worlds.inWorld(world, locked -> {
                if (store.removeRetiredGuests(world)) {
                    var audience = store.audience(world);
                    if (!audience.isEmpty()) notifications.publishAfterCommit(audience);
                }
                return null;
            });
        }
    }
}
