package at.htl.textadventure.application;

import at.htl.textadventure.application.session.PlayerSessionHandle;
import at.htl.textadventure.application.session.PlayerSessionService;
import at.htl.textadventure.config.WorldContentSource;
import at.htl.textadventure.persistence.GameplayStore;
import at.htl.textadventure.persistence.WorldImportRepository;
import at.htl.textadventure.realtime.AfterCommitNotificationPublisher;
import at.htl.textadventure.time.GameClockService;
import at.htl.textadventure.time.GameClockStore;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AdminWorldService {
    private final PlayerSessionService sessions;
    private final WorldContentSource source;
    private final WorldDefinitionSync synchronization;
    private final WorldImportRepository imports;
    private final GameClockStore clocks;
    private final GameClockService clock;
    private final GameplayStore gameplay;
    private final AfterCommitNotificationPublisher notifications;
    private final TransactionTemplate transactions;

    public AdminWorldService(PlayerSessionService sessions, WorldContentSource source, WorldDefinitionSync synchronization,
                             WorldImportRepository imports, GameClockStore clocks, GameClockService clock,
                             GameplayStore gameplay, AfterCommitNotificationPublisher notifications,
                             TransactionTemplate transactions) {
        this.sessions = sessions;
        this.source = source;
        this.synchronization = synchronization;
        this.imports = imports;
        this.clocks = clocks;
        this.clock = clock;
        this.gameplay = gameplay;
        this.notifications = notifications;
        this.transactions = transactions;
    }

    public void refresh(PlayerSessionHandle handle, boolean reset, String confirmation) {
        requireAdmin(handle);
        if (reset && !"RESET".equals(confirmation)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Reset confirmation is required.");
        }
        if (!source.configured()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "World content is not configured.");
        }

        transactions.executeWithoutResult(status -> {
            imports.lockImport();
            // A queued request may have lost its session during an earlier reset.
            requireAdmin(handle);
            var content = source.load();
            if (reset) imports.clearApplicationData();
            synchronization.synchronizeGameplay(content.world(), content.gameplay());
            var worldKey = content.world().world().worldKey();
            if (clocks.find(worldKey).isEmpty()) clock.initialize(worldKey);
            var audience = gameplay.audience(worldKey);
            if (!audience.isEmpty()) notifications.publishAfterCommit(audience);
        });
    }

    private void requireAdmin(PlayerSessionHandle handle) {
        if (!sessions.revalidate(handle).admin()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Administrator access is required.");
        }
    }
}
