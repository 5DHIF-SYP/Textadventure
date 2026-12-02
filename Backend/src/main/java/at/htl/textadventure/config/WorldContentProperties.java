package at.htl.textadventure.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.file.Path;

/** No implicit working-directory or classpath fallback. Null disables startup import. */
@ConfigurationProperties("app.world-content")
public record WorldContentProperties(Path path) {
}
