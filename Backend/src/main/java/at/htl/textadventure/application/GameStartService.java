package at.htl.textadventure.application;

import at.htl.textadventure.application.game.*;
import at.htl.textadventure.application.session.InvalidPlayerSessionException;
import at.htl.textadventure.domain.player.PlayerIdentity;
import at.htl.textadventure.persistence.*;
import at.htl.textadventure.realtime.AfterCommitNotificationPublisher;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Explicit, authenticated enrollment. GET/session authentication never spawns players. */
@Service
public class GameStartService {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(GameStartService.class);
    private final ObjectProvider<GameRuntime> runtime;
    private final GameplayStore store;
    private final PlayerStateRepository players;
    private final WorldDefinitionRepository definitions;
    private final WorldTransactions transactions;
    private final AfterCommitNotificationPublisher notifications;
    public GameStartService(ObjectProvider<GameRuntime> runtime, GameplayStore store, PlayerStateRepository players,
                            WorldDefinitionRepository definitions,WorldTransactions transactions,AfterCommitNotificationPublisher notifications) {
        this.runtime=runtime; this.store=store; this.players=players; this.definitions=definitions;
        this.transactions=transactions; this.notifications=notifications;
    }
    @Transactional
    public void start(PlayerIdentity identity) {
        LOG.info("game.start_requested playerId={}", identity.id());
        try {
            if(runtime.getIfAvailable()==null) throw new GameBoundaryException(GameBoundaryException.Reason.UNAVAILABLE);
            var existing=players.findById(identity.id());
            String world=existing.map(PlayerState::worldKey).orElseGet(store::availableWorld);
            transactions.inWorld(world,locked -> {
                if (!store.lockActiveIdentity(identity.id())) {
                    throw new InvalidPlayerSessionException();
                }
                var previous=players.findById(identity.id());
                var definition=definitions.findWorld(world).orElseThrow();
                var spawn=definitions.findTile(world,definition.startTileKey()).filter(TileDefinition::walkable)
                        .orElseThrow(() -> new GameBoundaryException(GameBoundaryException.Reason.WORLD_UNAVAILABLE));
                var player=players.createIfAbsent(identity.id(),world,identity.playerName(),spawn.tileKey());
                store.initialize(player);
                LOG.info("game.start_prepared playerId={} enrollment={} pendingCommit=true", identity.id(),
                        previous.isEmpty() ? "created" : "resumed");
                if(previous.isEmpty()) notifications.publishAfterCommit(store.audience(world));
                return player;
            });
        } catch (InvalidPlayerSessionException failure) {
            throw failure;
        } catch(RuntimeException failure) { throw GameBoundaryException.from(failure); }
    }
}
