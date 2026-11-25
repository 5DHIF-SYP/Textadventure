package at.htl.textadventure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

@ConfigurationProperties("app.sessions")
public record PlayerSessionProperties(@DefaultValue("30d") Duration ttl) {
    public PlayerSessionProperties {
        if (ttl == null || ttl.compareTo(Duration.ofSeconds(1)) < 0
                || ttl.compareTo(Duration.ofDays(365)) > 0) {
            throw new IllegalArgumentException("app.sessions.ttl must be between one second and 365 days.");
        }
    }
}
