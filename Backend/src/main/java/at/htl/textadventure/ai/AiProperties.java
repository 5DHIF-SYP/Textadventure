package at.htl.textadventure.ai;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Access to the school AI (E14-02), from {@code ai.*} in application.properties, which reads
 * {@code AI_BASE_URL}, {@code AI_MODEL} and {@code AI_API_KEY}.
 *
 * <p>The key only ever comes from the environment at runtime. {@link #toString()} never shows it.
 */
@ConfigurationProperties(prefix = "ai")
public record AiProperties(String baseUrl, String model, String apiKey) {

    /** True only if base URL, model and key are all set. */
    public boolean isComplete() {
        return hasText(baseUrl) && hasText(model) && hasText(apiKey);
    }

    @Override
    public String toString() {
        return "AiProperties[baseUrl=" + baseUrl + ", model=" + model
                + ", apiKey=" + (hasText(apiKey) ? "<set>" : "<not set>") + "]";
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
