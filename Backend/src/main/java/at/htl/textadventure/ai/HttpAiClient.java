package at.htl.textadventure.ai;

import com.fasterxml.jackson.core.JacksonException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Client for the school AI (E14-02): Open WebUI with the OpenAI-compatible
 * {@code POST {baseUrl}/chat/completions}.
 *
 * <p>Sends the instructions as {@code system} and the user message as {@code user} message with
 * temperature 0, and returns {@code choices[0].message.content} without a leading
 * {@code <think>} block and without a surrounding Markdown code block.
 *
 * <p>Every failure (timeout, HTTP error, broken JSON, empty answer) becomes an
 * {@link AiUnavailableException} (E01-06, NFR-13). Its message names only the HTTP status or the
 * type of the error, never the key, the request or the response body.
 */
public final class HttpAiClient implements AiClient {

    /** Timeout for connecting and for reading the answer. */
    public static final Duration TIMEOUT = Duration.ofSeconds(8);
    public static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(2);
    public static final int MAX_HTTP_RESPONSE_BYTES = 65_536;

    private static final Pattern THINK_BLOCK = Pattern.compile("\\A\\s*<think>.*?</think>", Pattern.DOTALL);
    private static final Pattern CODE_BLOCK = Pattern.compile("\\A```[\\w-]*\\s*(.*?)\\s*```\\z", Pattern.DOTALL);

    private final ObjectMapper json = new ObjectMapper();
    private final boolean configured;
    private final String baseUrl;
    private final String model;
    private final RestClient rest;

    /** Production client with {@link #TIMEOUT} for connect and read. */
    public static HttpAiClient create(AiProperties properties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(CONNECT_TIMEOUT);
        requestFactory.setReadTimeout(TIMEOUT);
        return new HttpAiClient(RestClient.builder().requestFactory(requestFactory), properties);
    }

    /** For tests: the builder may already be bound to a mock server. */
    HttpAiClient(RestClient.Builder builder, AiProperties properties) {
        Objects.requireNonNull(builder, "builder must not be null");
        Objects.requireNonNull(properties, "properties must not be null");
        this.configured = properties.isComplete();
        this.baseUrl = properties.baseUrl();
        this.model = properties.model();
        this.rest = configured
                ? builder.baseUrl(withoutTrailingSlash(properties.baseUrl()))
                        .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + properties.apiKey())
                        .build()
                : null;
    }

    @Override
    public boolean isConfigured() {
        return configured;
    }

    @Override
    public String complete(String instructions, String userMessage) throws AiUnavailableException {
        return clean(rawContent(instructions, userMessage));
    }

    /** {@code choices[0].message.content} exactly as the AI sent it. */
    String rawContent(String instructions, String userMessage) throws AiUnavailableException {
        if (!configured) {
            throw new AiUnavailableException("AI client is not configured");
        }
        String body;
        try {
            var response = rest.post()
                    .uri("/chat/completions")
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(requestBody(instructions, userMessage))
                    .exchange((request, reply) -> {
                        int status=reply.getStatusCode().value();
                        // Never consume/log an error body which may echo secrets from the upstream.
                        if(status<200 || status>=300) return new BoundedResponse(status,new byte[0]);
                        byte[] bytes=reply.getBody().readNBytes(MAX_HTTP_RESPONSE_BYTES+1);
                        if(bytes.length>MAX_HTTP_RESPONSE_BYTES) throw new IllegalStateException("AI response exceeds limit");
                        return new BoundedResponse(status,bytes);
                    });
            if(response==null) throw new AiUnavailableException("AI answer is empty");
            if(response.status()<200 || response.status()>=300)
                throw new AiUnavailableException("AI request failed with HTTP " + response.status());
            body=new String(response.body(),StandardCharsets.UTF_8);
        } catch (RestClientResponseException e) {
            throw new AiUnavailableException("AI request failed with HTTP " + e.getStatusCode().value());
        } catch (RestClientException e) {
            throw new AiUnavailableException("AI request failed: " + e.getMostSpecificCause().getClass().getSimpleName());
        } catch (RuntimeException e) {
            throw new AiUnavailableException("AI request failed: " + e.getClass().getSimpleName());
        }
        return content(body);
    }

    private record BoundedResponse(int status,byte[] body) { }

    private String requestBody(String instructions, String userMessage) {
        ObjectNode request = json.createObjectNode();
        request.put("model", model);
        request.put("temperature", 0);
        request.put("stream", false);
        request.put("max_tokens", 1024);
        ArrayNode messages = request.putArray("messages");
        messages.addObject().put("role", "system").put("content", instructions);
        messages.addObject().put("role", "user").put("content", userMessage);
        return request.toString();
    }

    private String content(String body) throws AiUnavailableException {
        if (body == null || body.isBlank()) {
            throw new AiUnavailableException("AI answer is empty");
        }
        JsonNode root;
        try {
            root = json.readTree(body);
        } catch (JacksonException e) {
            throw new AiUnavailableException("AI answer is not valid JSON");
        }
        JsonNode content = root.path("choices").path(0).path("message").path("content");
        if (!content.isTextual() || content.textValue().isBlank()) {
            throw new AiUnavailableException("AI answer has no content");
        }
        return content.textValue();
    }

    /** Removes a leading {@code <think>...</think>} block and a surrounding Markdown code block. */
    static String clean(String content) throws AiUnavailableException {
        String text = THINK_BLOCK.matcher(content).replaceFirst("").strip();
        Matcher codeBlock = CODE_BLOCK.matcher(text);
        if (codeBlock.matches()) {
            text = codeBlock.group(1).strip();
        }
        if (text.isEmpty()) {
            throw new AiUnavailableException("AI answer has no content");
        }
        return text;
    }

    private static String withoutTrailingSlash(String url) {
        String trimmed = url.strip();
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }

    @Override
    public String toString() {
        return "HttpAiClient[baseUrl=" + baseUrl + ", model=" + model + ", configured=" + configured + "]";
    }
}
