package at.htl.textadventure.config;

import at.htl.textadventure.application.session.ActiveDirectory;
import at.htl.textadventure.application.session.SchoolDirectory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({PlayerSessionProperties.class, SchoolLdapProperties.class})
public class PlayerSessionConfiguration {
    @Bean
    @ConditionalOnMissingBean(Clock.class)
    public Clock playerSessionClock() {
        return Clock.systemUTC();
    }

    @Bean
    @ConditionalOnMissingBean(SchoolDirectory.class)
    public SchoolDirectory schoolDirectory(SchoolLdapProperties properties) {
        return new ActiveDirectory(properties);
    }
}
