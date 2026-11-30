package at.htl.textadventure.ai;

/**
 * Port to a language model, replaceable per provider (E14-03). The school AI (E14-02) gets its
 * own implementation once the access data is available; until then {@link DisabledAiClient} is used.
 *
 * <p>Implementations must enforce their own timeout, must not log or return API keys, and must
 * report every failure (timeout, HTTP error, rate limit, empty answer) as
 * {@link AiUnavailableException} so the game keeps running without the AI (E01-06, NFR-13).
 */
public interface AiClient {

    /**
     * Sends one request to the model.
     *
     * @param instructions fixed rules and output schema, written by the game, never by the player
     * @param userMessage  the data to interpret; contains the player text as a JSON field
     * @return the raw text answer of the model
     * @throws AiUnavailableException on timeout, error or rate limit
     */
    String complete(String instructions, String userMessage) throws AiUnavailableException;

    /**
     * False if no AI is set up at all. Then it is never called, and text the parser does not
     * understand stays a plain {@code UNKNOWN_COMMAND} instead of {@code AI_UNAVAILABLE}.
     */
    default boolean isConfigured() {
        return true;
    }
}
