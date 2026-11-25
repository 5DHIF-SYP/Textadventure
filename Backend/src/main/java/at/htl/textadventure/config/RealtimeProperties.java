package at.htl.textadventure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import java.time.Duration;

@ConfigurationProperties("app.realtime")
public record RealtimeProperties(@DefaultValue("15s") Duration heartbeatInterval,
                                 @DefaultValue("60s") Duration maxConnectionAge,
                                 @DefaultValue("128") int maxConnections,
                                 @DefaultValue("3") int maxConnectionsPerPlayer,
                                 @DefaultValue("32") int pendingMessages) {
    public RealtimeProperties {
        if (heartbeatInterval == null || heartbeatInterval.compareTo(Duration.ofSeconds(1)) < 0
                || heartbeatInterval.compareTo(Duration.ofSeconds(60)) > 0
                || maxConnectionAge == null || maxConnectionAge.compareTo(heartbeatInterval) <= 0
                || maxConnectionAge.compareTo(Duration.ofMinutes(10)) > 0
                || maxConnections < 1 || maxConnections > 512 || maxConnectionsPerPlayer < 1
                || maxConnectionsPerPlayer > 16 || maxConnectionsPerPlayer > maxConnections
                || pendingMessages < 1 || pendingMessages > 256) {
            throw new IllegalArgumentException("Invalid bounded real-time connection/heartbeat settings.");
        }
    }
}
