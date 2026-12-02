package at.htl.textadventure.ai;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.ConnectException;
import java.net.SocketTimeoutException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/** No real network: every request goes to a MockRestServiceServer. */
class HttpAiClientTest {

    private static final String KEY = "test-key-not-real";
    private static final AiProperties PROPERTIES = new AiProperties("https://ai.example/api/", "test-model", KEY);
    private static final String URL = "https://ai.example/api/chat/completions";

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

    @Test
    void nfr06RejectsOversizedHttpEnvelopeBeforeParsing() {
        server.expect(requestTo(URL)).andRespond(withSuccess("x".repeat(HttpAiClient.MAX_HTTP_RESPONSE_BYTES+1),MediaType.APPLICATION_JSON));
        assertThrows(AiUnavailableException.class,() -> client.complete("rules","message"));
    }
    private final HttpAiClient client = new HttpAiClient(builder, PROPERTIES);

    private static String answer(String content) {
        String escaped = content.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n");
        return "{\"choices\":[{\"index\":0,\"message\":{\"role\":\"assistant\",\"content\":\"" + escaped + "\"}}]}";
    }

    private void respondWith(String content) {
        server.expect(requestTo(URL)).andRespond(withSuccess(answer(content), MediaType.APPLICATION_JSON));
    }

    @Test
    @DisplayName("E14-02: sends model, temperature 0 and system + user message with the bearer key")
    void sendsOpenAiCompatibleRequest() throws Exception {
        server.expect(requestTo(URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + KEY))
                .andExpect(header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE))
                .andExpect(jsonPath("$.model").value("test-model"))
                .andExpect(jsonPath("$.temperature").value(0))
                .andExpect(jsonPath("$.messages.length()").value(2))
                .andExpect(jsonPath("$.messages[0].role").value("system"))
                .andExpect(jsonPath("$.messages[0].content").value("the rules"))
                .andExpect(jsonPath("$.messages[1].role").value("user"))
                .andExpect(jsonPath("$.messages[1].content").value("{\"playerText\":\"glance\"}"))
                .andRespond(withSuccess(answer("{\"type\":\"LOOK\"}"), MediaType.APPLICATION_JSON));

        assertEquals("{\"type\":\"LOOK\"}", client.complete("the rules", "{\"playerText\":\"glance\"}"));
        server.verify();
    }

    @Test
    @DisplayName("E14-02: a leading <think> block is removed")
    void removesThinkBlock() throws Exception {
        respondWith("<think>\nThe player wants to look around.\n</think>\n\n{\"type\":\"LOOK\"}");

        assertEquals("{\"type\":\"LOOK\"}", client.complete("rules", "message"));
    }

    @Test
    @DisplayName("E14-02: a Markdown code block around the JSON is removed, also after a <think> block")
    void removesCodeBlock() throws Exception {
        respondWith("```json\n{\"type\":\"INVENTORY\"}\n```");
        assertEquals("{\"type\":\"INVENTORY\"}", client.complete("rules", "message"));

        server.reset();
        respondWith("<think>ok</think>\n```\n{\"type\":\"HELP\"}\n```\n");
        assertEquals("{\"type\":\"HELP\"}", client.complete("rules", "message"));
    }

    @Test
    @DisplayName("E01-06: text around a code block is left as it is, so the mapper rejects it")
    void keepsTextAroundCodeBlock() throws Exception {
        respondWith("Sure!\n```json\n{\"type\":\"LOOK\"}\n```");

        assertEquals("Sure!\n```json\n{\"type\":\"LOOK\"}\n```", client.complete("rules", "message"));
    }

    @Test
    @DisplayName("E01-06 / NFR-13: HTTP 401 is AiUnavailableException without the key")
    void unauthorizedIsUnavailable() {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.UNAUTHORIZED)
                .body("{\"detail\":\"Invalid key " + KEY + "\"}").contentType(MediaType.APPLICATION_JSON));

        var exception = assertThrows(AiUnavailableException.class, () -> client.complete("rules", "message"));
        assertEquals("AI request failed with HTTP 401", exception.getMessage());
        assertFalse(exception.toString().contains(KEY));
    }

    @Test
    @DisplayName("E01-06 / NFR-13: HTTP 500 and 429 are AiUnavailableException")
    void serverErrorIsUnavailable() {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));
        assertEquals("AI request failed with HTTP 500",
                assertThrows(AiUnavailableException.class, () -> client.complete("rules", "message")).getMessage());

        server.reset();
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        assertEquals("AI request failed with HTTP 429",
                assertThrows(AiUnavailableException.class, () -> client.complete("rules", "message")).getMessage());
    }

    @Test
    @DisplayName("E01-06 / NFR-13: connection errors and timeouts are AiUnavailableException")
    void connectionErrorIsUnavailable() {
        server.expect(requestTo(URL)).andRespond(withException(new ConnectException("Connection refused")));
        assertEquals("AI request failed: ConnectException",
                assertThrows(AiUnavailableException.class, () -> client.complete("rules", "message")).getMessage());

        server.reset();
        server.expect(requestTo(URL)).andRespond(withException(new SocketTimeoutException("Read timed out")));
        assertEquals("AI request failed: SocketTimeoutException",
                assertThrows(AiUnavailableException.class, () -> client.complete("rules", "message")).getMessage());
    }

    @Test
    @DisplayName("E01-06: empty choices, missing or empty content and broken JSON are AiUnavailableException")
    void emptyOrBrokenAnswersAreUnavailable() {
        for (String body : new String[] {
                "{\"choices\":[]}",
                "{}",
                "{\"choices\":[{\"message\":{\"role\":\"assistant\"}}]}",
                "{\"choices\":[{\"message\":{\"content\":null}}]}",
                "{\"choices\":[{\"message\":{\"content\":\"   \"}}]}",
                "{\"choices\":[{\"message\":{\"content\":\"<think>only thinking</think>\"}}]}",
                "{\"choices\":[{\"message\":{\"content\":42}}]}",
                "not json at all",
                ""}) {
            server.reset();
            server.expect(requestTo(URL)).andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

            assertThrows(AiUnavailableException.class, () -> client.complete("rules", "message"), body);
        }
    }

    @Test
    @DisplayName("E14-03: without key, URL or model the client is not configured and sends nothing")
    void incompleteConfigurationSendsNothing() {
        for (AiProperties incomplete : new AiProperties[] {
                new AiProperties("https://ai.example/api", "test-model", ""),
                new AiProperties("https://ai.example/api", "test-model", null),
                new AiProperties("", "test-model", KEY),
                new AiProperties("https://ai.example/api", " ", KEY)}) {
            RestClient.Builder unboundBuilder = RestClient.builder();
            MockRestServiceServer unused = MockRestServiceServer.bindTo(unboundBuilder).build();
            HttpAiClient notConfigured = new HttpAiClient(unboundBuilder, incomplete);

            assertFalse(notConfigured.isConfigured());
            assertThrows(AiUnavailableException.class, () -> notConfigured.complete("rules", "message"));
            unused.verify();
        }
        assertTrue(client.isConfigured());
    }

    @Test
    @DisplayName("NFR-12: toString of client and properties never shows the key")
    void keyIsNeverPrinted() {
        assertFalse(client.toString().contains(KEY));
        assertFalse(PROPERTIES.toString().contains(KEY));
        assertTrue(PROPERTIES.toString().contains("apiKey=<set>"));
        assertTrue(new AiProperties("u", "m", "").toString().contains("apiKey=<not set>"));
    }
}
