package at.htl.textadventure.config;

import at.htl.textadventure.application.session.PlayerSessionService;
import at.htl.textadventure.application.PlayerPresence;
import at.htl.textadventure.realtime.RealtimeHub;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import java.time.Clock;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(RealtimeProperties.class)
public class RealtimeConfiguration {
    @Bean(destroyMethod = "shutdownNow")
    public ExecutorService realtimeDeliveryExecutor() {
        return new ThreadPoolExecutor(4, 4, 0, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(128),
                Thread.ofPlatform().daemon().name("realtime-writer-", 0).factory(), new ThreadPoolExecutor.AbortPolicy());
    }

    @Bean(destroyMethod = "shutdown")
    public ExecutorService realtimeCloseExecutor() {
        // Global capacity includes pending closes and is at most 512, bounding this queue.
        return new ThreadPoolExecutor(2, 2, 0, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(512),
                Thread.ofPlatform().daemon().name("realtime-close-", 0).factory(), new ThreadPoolExecutor.AbortPolicy());
    }

    @Bean(destroyMethod = "close")
    public RealtimeHub realtimeHub(PlayerSessionService sessions, PlayerPresence presence, Clock clock, RealtimeProperties properties,
                                   @Qualifier("realtimeDeliveryExecutor") ExecutorService executor,
                                   @Qualifier("realtimeCloseExecutor") ExecutorService closeExecutor) {
        return new RealtimeHub(sessions, presence, clock, properties, executor, closeExecutor);
    }

    @Bean(destroyMethod = "shutdownNow")
    public ScheduledExecutorService realtimeHeartbeatScheduler(RealtimeHub hub, RealtimeProperties properties) {
        var scheduler = Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().name("realtime-heartbeat").factory());
        scheduler.scheduleAtFixedRate(hub::maintain, properties.heartbeatInterval().toMillis(),
                properties.heartbeatInterval().toMillis(), TimeUnit.MILLISECONDS);
        return scheduler;
    }
}
