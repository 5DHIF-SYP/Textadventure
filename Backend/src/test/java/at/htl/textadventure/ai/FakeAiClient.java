package at.htl.textadventure.ai;

import java.util.ArrayList;
import java.util.List;

/** Returns fixed answers in order; the last one repeats. Records every request. */
final class FakeAiClient implements AiClient {

    record Request(String instructions, String userMessage) {
    }

    private final List<Object> answers;
    private final List<Request> requests = new ArrayList<>();

    private FakeAiClient(List<Object> answers) {
        this.answers = List.copyOf(answers);
    }

    /** Always answers with this text. */
    static FakeAiClient answering(String... answers) {
        return new FakeAiClient(List.of((Object[]) answers));
    }

    /** Each element is either a String answer or an AiUnavailableException to throw. */
    static FakeAiClient sequence(Object... answers) {
        return new FakeAiClient(List.of(answers));
    }

    static FakeAiClient timingOut() {
        return sequence(new AiUnavailableException("timeout"));
    }

    @Override
    public String complete(String instructions, String userMessage) throws AiUnavailableException {
        requests.add(new Request(instructions, userMessage));
        Object answer = answers.get(Math.min(requests.size(), answers.size()) - 1);
        if (answer instanceof AiUnavailableException exception) {
            throw exception;
        }
        return (String) answer;
    }

    int calls() {
        return requests.size();
    }

    Request lastRequest() {
        return requests.getLast();
    }
}
