package at.htl.textadventure.application;

import at.htl.textadventure.domain.DailyScheduleRules;
import at.htl.textadventure.persistence.GameplayStore;
import at.htl.textadventure.realtime.AfterCommitNotificationPublisher;
import at.htl.textadventure.time.GameClockService;
import at.htl.textadventure.time.GameClockStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.TreeMap;
import java.util.random.RandomGenerator;

/** World-locked time transitions, independent of player commands, with durable once decisions. */
@Service
@ConditionalOnProperty(name="app.world-content.path")
public class WorldTimelineService {
    private final GameplayStore store;
    private final WorldTransactions transactions;
    private final GameClockService clock;
    private final GameClockStore clocks;
    private final RandomGenerator random;
    private final AfterCommitNotificationPublisher notifications;
    private final boolean automaticTimeline;
    private volatile boolean ready;
    @org.springframework.context.event.EventListener(org.springframework.boot.context.event.ApplicationReadyEvent.class)
    public void ready() { ready=true; }
    public WorldTimelineService(GameplayStore store,WorldTransactions transactions,GameClockService clock,
            GameClockStore clocks,RandomGenerator random,AfterCommitNotificationPublisher notifications,
            @Value("${game.timeline.enabled:true}") boolean automaticTimeline) {
        this.store=store; this.transactions=transactions; this.clock=clock; this.clocks=clocks;
        this.random=random; this.notifications=notifications;
        this.automaticTimeline=automaticTimeline;
    }
    @Scheduled(fixedDelayString="${game.timeline.tick-ms:1000}",initialDelayString="${game.timeline.initial-delay-ms:5000}")
    public void tick() {
        if(!ready || !automaticTimeline) return;
        for(var world:clocks.findWorldKeys()) {
            if(clocks.find(world).isEmpty()) continue; // Startup clock initialization has not completed.
            try { refresh(world); }
            catch(RuntimeException failure) {
                org.slf4j.LoggerFactory.getLogger(getClass()).error("World timeline update failed for {}; transaction rolled back",world,failure);
            }
        }
    }
    public void refresh(String world) {
        transactions.inWorld(world,ignored -> {
            var definitions=store.content(world);
            var time=clock.current(world); var now=LocalDateTime.of(time.date(),time.time());
            var before=store.worldState(world);
            var after=before.withNpcTiles(DailyScheduleRules.locations(definitions,before.npcTileKeys(),now));
            var economy=definitions.economy();
            if(economy.coinIntervalSeconds()>0) {
                long period=time.elapsed().getSeconds()/economy.coinIntervalSeconds();
                long previous=store.coinPeriod(world);
                if(period<previous) throw new IllegalStateException("Recurring story time cannot move backwards");
                if(period>previous) {
                    int cap=definitions.items().stream().filter(i -> i.key().equals(economy.coinItemKey())).findFirst().orElseThrow().maxStack();
                    var items=new TreeMap<>(after.itemsOn(economy.coinTileKey()));int count=items.getOrDefault(economy.coinItemKey(),0);
                    int added=(int)Math.min(period-previous,Math.max(0,cap-count));
                    if(added>0) { items.put(economy.coinItemKey(),count+added);after=after.withItemsOn(economy.coinTileKey(),items); }
                    store.saveCoinPeriod(world,period);
                }
            }
            var evaluated=store.evaluatedWorldEvents(world);
            boolean announcement=false;
            var due=definitions.events().stream().filter(e -> e.triggerType().equals("GAME_TIME") && !evaluated.contains(e.key())
                    && !LocalDateTime.parse(e.targetKey()).isAfter(now))
                    .sorted(Comparator.comparing((at.htl.textadventure.worlddefinition.GameplayDefinitions.EventDefinition e) -> LocalDateTime.parse(e.targetKey())).thenComparing(e -> e.key())).toList();
            for(var event:due) {
                boolean fires=event.chancePercent()==100 || event.chancePercent()>0 && random.nextDouble(100)<event.chancePercent();
                if(fires) for(var action:event.actions()) {
                    switch(action.type()) {
                        case "OPEN_OBJECT" -> after=after.withOpenedObject(action.objectKey());
                        case "SPAWN_ITEM" -> {
                            var items=new TreeMap<>(after.itemsOn(action.tileKey())); items.merge(action.itemKey(),action.amount(),Math::addExact);
                            after=after.withItemsOn(action.tileKey(),items);
                        }
                        case "SHOW_MESSAGE" -> { store.announce(world,event.key(),action.text()); announcement=true; }
                        default -> throw new IllegalStateException("Unsupported world event action");
                    }
                }
                store.recordWorldEvent(world,event.key(),fires);
            }
            if(!before.equals(after)) store.saveWorld(world,after);
            if (announcement || !before.equals(after)) {
                var audience = store.audience(world);
                if (!audience.isEmpty()) notifications.publishAfterCommit(audience);
            }
            return null;
        });
    }
}
