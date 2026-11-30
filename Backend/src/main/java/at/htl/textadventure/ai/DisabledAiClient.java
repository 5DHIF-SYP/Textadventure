package at.htl.textadventure.ai;

/**
 * Used while there is no access to the school AI. It counts as not configured, so text the parser
 * does not understand is answered with {@code UNKNOWN_COMMAND}. A direct call always fails.
 */
public final class DisabledAiClient implements AiClient {

    @Override
    public String complete(String instructions, String userMessage) throws AiUnavailableException {
        throw new AiUnavailableException("AI client is disabled");
    }

    @Override
    public boolean isConfigured() {
        return false;
    }
}
