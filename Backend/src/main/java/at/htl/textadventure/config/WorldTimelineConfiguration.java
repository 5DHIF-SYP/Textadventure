package at.htl.textadventure.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration(proxyBeanMethods=false)
@EnableScheduling
@ConditionalOnProperty(name="game.timeline.enabled",havingValue="true",matchIfMissing=true)
public class WorldTimelineConfiguration { }
