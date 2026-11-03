package com.bookstore.ai.llm;

import com.bookstore.config.AiProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/**
 * Provider LLM dùng Gemini (Google) qua REST native (docs/08 §1.4, đa phương thức):
 * hỗ trợ vision (ảnh inline base64) và JSON mode ({@code responseMimeType: application/json})
 * với tier miễn phí của Google AI Studio — không cần thẻ.
 *
 * <p>Bật bằng {@code AI_LLM_PROVIDER=gemini} + {@code AI_LLM_API_KEY} (hoặc OPENAI_API_KEY — khóa
 * Gemini lấy từ aistudio.google.com), {@code AI_LLM_BASE_URL} mặc định là
 * {@code https://generativelanguage.googleapis.com/v1beta}.
 */
@Component
@ConditionalOnProperty(name = "ai.llm.provider", havingValue = "gemini")
public class GeminiLlmProvider implements LlmProvider {

    private static final Logger log = LoggerFactory.getLogger(GeminiLlmProvider.class);

    private static final String DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com/v1beta";
    /**
     * Model flash-lite (nhanh, re, khong "suy nghi" nang) — cac model gemini-2.x/3.x-full flash
     * goi tu dong "suy nghi" lam tieu ton token khiến JSON bi cat cụt (MAX_TOKENS), va gemini-2.5*
     * khong con cap cho nguoi dung moi. Lua chon nay lam viec tot voi JSON mode va vision.
     */
    private static final String DEFAULT_MODEL = "gemini-flash-lite-latest";
    /** Giá trị mặc định chung của {@code AI_LLM_MODEL} trong application.yml — coi như "chưa đặt" ở đây. */
    private static final String SHARED_DEFAULT_MODEL = "gpt-4o-mini";
    /** Retry lỗi nhất thời (429/5xx/timeout/mất kết nối) để giảm fallback khi free-tier bận. */
    private static final int MAX_ATTEMPTS = 3;
    private static final long[] RETRY_BACKOFF_MS = {500L, 1500L};

    private final ObjectMapper objectMapper;
    private final String apiKey;
    private final String model;
    private final String endpointPrefix;
    private final double temperature;
    private final int maxTokens;
    private final long timeoutMs;
    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .build();
    private final ExecutorService executor = Executors.newCachedThreadPool(runnable -> {
        Thread thread = new Thread(runnable, "ai-gemini-call");
        thread.setDaemon(true);
        return thread;
    });

    public GeminiLlmProvider(AiProperties props, ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        AiProperties.Llm config = props.llm();
        if (config.apiKey() == null || config.apiKey().isBlank()) {
            throw new IllegalStateException(
                    "AI_LLM_PROVIDER=gemini nhưng thiếu khóa Gemini (AI_LLM_API_KEY / OPENAI_API_KEY). "
                    + "Lấy khóa miễn phí tại https://aistudio.google.com/apikey");
        }
        this.apiKey = config.apiKey();
        this.model = resolveModel(config.model());
        this.endpointPrefix = normalizeEndpointPrefix(config.baseUrl());
        this.temperature = config.temperature();
        this.maxTokens = config.maxTokens();
        this.timeoutMs = config.timeoutMs();
        log.info("GeminiLlmProvider ready: model={} endpoint={}", model, endpointPrefix);
    }

    /** Chỉ fallback model mặc định khi chưa đặt; nếu user đặt model riêng (vd gemini-2.0-flash) thì dùng luôn. */
    private static String resolveModel(String configured) {
        if (configured == null || configured.isBlank() || SHARED_DEFAULT_MODEL.equalsIgnoreCase(configured.trim())) {
            return DEFAULT_MODEL;
        }
        return configured.trim();
    }

    private static String normalizeEndpointPrefix(String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) {
            return DEFAULT_BASE_URL;
        }
        String base = baseUrl.strip();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        // Nếu vô tình dùng đúng base URL embedding (đuôi /v1beta/openai) thì bỏ /openai.
        if (base.endsWith("/v1beta/openai")) {
            base = base.substring(0, base.length() - "/openai".length());
        } else if (base.endsWith("/openai")) {
            base = base.substring(0, base.length() - "/openai".length());
        }
        if (!base.contains("/v1beta") && !base.contains("/v1")) {
            base = base + "/v1beta";
        }
        return base;
    }

    @Override
    public String provider() {
        return "gemini";
    }

    @Override
    public String model() {
        return model;
    }

    @Override
    public LlmResult complete(LlmRequest request) {
        ObjectNode payload = buildPayload(request);
        LlmException last = null;
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                HttpResponse<String> response = execute(payload);
                if (response.statusCode() >= 300) {
                    throw new LlmException("Gemini lỗi HTTP " + response.statusCode() + ": " + errorHint(response.body()),
                            null, isRetryableStatus(response.statusCode()));
                }
                String text = extractText(response.body());
                if (text == null || text.isBlank()) {
                    throw new LlmException("Gemini trả nội dung rỗng.", null, true);
                }
                return new LlmResult(text);
            } catch (LlmException ex) {
                last = ex;
                if (!ex.isTransientError() || attempt == MAX_ATTEMPTS) {
                    throw ex;
                }
                log.warn("Gemini gọi LLM thất bại (lần {}/{}): {} — retry sau {}ms",
                        attempt, MAX_ATTEMPTS, ex.getMessage(), RETRY_BACKOFF_MS[attempt - 1]);
                sleepQuietly(RETRY_BACKOFF_MS[attempt - 1]);
            }
        }
        throw last;
    }

    /**
     * Streaming thật qua {@code :streamGenerateContent?alt=sse} — phát từng mảnh text
     * ngay khi Gemini sinh ra, giúp UI hiện chữ dần thay vì đợi cả JSON.
     *
     * <p>Chạy đồng bộ trên luồng gọi (đã là luồng SSE riêng); timeout của request chặn
     * treo vô hạn. Mọi lỗi ném {@link LlmException} để tầng advisor retry bằng
     * {@link #complete} (không phát lại token, tránh trùng chữ).
     */
    @Override
    public void stream(LlmRequest request, java.util.function.Consumer<String> onDelta) {
        ObjectNode payload = buildPayload(request);
        try {
            HttpRequest httpRequest = HttpRequest.newBuilder()
                    .uri(URI.create(endpointPrefix + "/models/" + model + ":streamGenerateContent?alt=sse"))
                    .header("Content-Type", "application/json")
                    .header("X-Goog-Api-Key", apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(payload.toString(), StandardCharsets.UTF_8))
                    .timeout(Duration.ofMillis(timeoutMs))
                    .build();
            HttpResponse<java.util.stream.Stream<String>> response =
                    client.send(httpRequest, HttpResponse.BodyHandlers.ofLines());
            if (response.statusCode() >= 300) {
                String hint;
                try (java.util.stream.Stream<String> body = response.body()) {
                    hint = body.limit(5).reduce("", (a, b) -> a + ' ' + b);
                }
                throw new LlmException("Gemini stream lỗi HTTP " + response.statusCode() + ": " + errorHint(hint),
                        null, isRetryableStatus(response.statusCode()));
            }
            StringBuilder emitted = new StringBuilder();
            try (java.util.stream.Stream<String> lines = response.body()) {
                lines.forEach(line -> {
                    if (line == null || !line.startsWith("data:")) {
                        return;
                    }
                    String data = line.substring("data:".length()).trim();
                    if (data.isEmpty() || "[DONE]".equals(data)) {
                        return;
                    }
                    String delta = extractStreamDelta(data);
                    if (delta != null && !delta.isEmpty()) {
                        emitted.append(delta);
                        if (onDelta != null) {
                            onDelta.accept(delta);
                        }
                    }
                });
            }
            if (emitted.isEmpty()) {
                throw new LlmException("Gemini stream không trả nội dung.", null, true);
            }
        } catch (LlmException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new LlmException("Gọi Gemini stream thất bại: " + rootMessage(ex), ex,
                    isRetryableCause(rootCause(ex)));
        }
    }

    /** Bóc text của một khung SSE Gemini ({@code candidates[0].content.parts[*].text}). */
    private String extractStreamDelta(String json) {
        try {
            JsonNode root = objectMapper.readTree(json);
            JsonNode candidates = root.path("candidates");
            if (!candidates.isArray() || candidates.isEmpty()) {
                return null;
            }
            JsonNode candidate = candidates.path(0);
            if ("MAX_TOKENS".equals(candidate.path("finishReason").asText(""))) {
                throw new LlmException("Gemini cắt cụt kết quả khi stream (MAX_TOKENS).", null, true);
            }
            JsonNode parts = candidate.path("content").path("parts");
            StringBuilder sb = new StringBuilder();
            for (JsonNode part : parts) {
                String text = part.path("text").asText(null);
                if (text != null && !text.isEmpty()) {
                    sb.append(text);
                }
            }
            return sb.toString();
        } catch (LlmException ex) {
            throw ex;
        } catch (Exception ex) {
            return null;
        }
    }

    private HttpResponse<String> execute(ObjectNode payload) throws LlmException {
        try {
            Future<HttpResponse<String>> future = executor.submit(() -> {
                HttpRequest httpRequest = HttpRequest.newBuilder()
                        .uri(URI.create(endpointPrefix + "/models/" + model + ":generateContent"))
                        .header("Content-Type", "application/json")
                        .header("X-Goog-Api-Key", apiKey)
                        .POST(HttpRequest.BodyPublishers.ofString(payload.toString(), StandardCharsets.UTF_8))
                        .timeout(Duration.ofMillis(timeoutMs))
                        .build();
                return client.send(httpRequest, HttpResponse.BodyHandlers.ofString());
            });
            return future.get(timeoutMs + 2000, TimeUnit.MILLISECONDS);
        } catch (java.util.concurrent.TimeoutException ex) {
            throw new LlmException("Gemini timeout sau " + timeoutMs + "ms.", ex, true);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new LlmException("Gọi Gemini bị ngắt.", ex);
        } catch (java.util.concurrent.ExecutionException ex) {
            Throwable cause = rootCause(ex.getCause());
            throw new LlmException("Gọi Gemini thất bại: " + rootMessage(ex.getCause()), ex, isRetryableCause(cause));
        }
    }

    private static boolean isRetryableStatus(int status) {
        return status == 429 || status >= 500;
    }

    private static boolean isRetryableCause(Throwable cause) {
        Throwable current = cause;
        while (current != null) {
            if (current instanceof java.io.IOException || current instanceof java.util.concurrent.TimeoutException) {
                return true;
            }
            String message = current.getMessage();
            if (message != null && (message.contains("Connection reset")
                    || message.contains("timed out") || message.contains("Read timed out"))) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private static Throwable rootCause(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null && current.getCause() != current) {
            current = current.getCause();
        }
        return current;
    }

    private static void sleepQuietly(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    private ObjectNode buildPayload(LlmRequest request) {
        ObjectNode root = objectMapper.createObjectNode();

        ObjectNode system = root.putObject("systemInstruction");
        system.putArray("parts").addObject().put("text",
                request.systemPrompt() == null ? "" : request.systemPrompt());

        ArrayNode contents = root.putArray("contents");
        ObjectNode user = contents.addObject();
        user.put("role", "user");
        ArrayNode parts = user.putArray("parts");
        parts.addObject().put("text", request.userPrompt() == null ? "" : request.userPrompt());
        if (request.hasImages()) {
            for (LlmRequest.LlmImage image : request.images()) {
                ObjectNode inline = parts.addObject().putObject("inlineData");
                inline.put("mimeType", image.mimeType());
                inline.put("data", Base64.getEncoder().encodeToString(image.bytes()));
            }
        }

        ObjectNode generation = root.putObject("generationConfig");
        generation.put("temperature", temperature);
        generation.put("maxOutputTokens", maxTokens);
        if (request.jsonMode()) {
            generation.put("responseMimeType", "application/json");
        }
        return root;
    }

    private String extractText(String body) {
        try {
            JsonNode root = objectMapper.readTree(body);
            JsonNode candidates = root.path("candidates");
            if (!candidates.isArray() || candidates.isEmpty()) {
                return null;
            }
            JsonNode candidate = candidates.path(0);
            // Cắt cụt (JSON hỏng) giống lỗi nhất thời: retry có thể ra kết quả đủ dài lần sau,
            // và thông điệp rõ hơn "JSON không hợp lệ". (transient=true để provider retry.)
            String finishReason = candidate.path("finishReason").asText("");
            if ("MAX_TOKENS".equals(finishReason)) {
                throw new LlmException("Gemini cắt cụt kết quả (MAX_TOKENS, maxOutputTokens="
                        + maxTokens + ").", null, true);
            }
            JsonNode parts = candidate.path("content").path("parts");
            StringBuilder sb = new StringBuilder();
            for (JsonNode part : parts) {
                String text = part.path("text").asText(null);
                if (text != null && !text.isBlank()) {
                    sb.append(text);
                }
            }
            return sb.toString();
        } catch (LlmException ex) {
            throw ex;
        } catch (Exception ex) {
            return null;
        }
    }

    private static String errorHint(String body) {
        if (body == null || body.isBlank()) {
            return body == null ? "" : body;
        }
        String hint = body.length() > 500 ? body.substring(0, 500) + "…" : body;
        return hint.replaceAll("\\s+", " ").trim();
    }

    private static String rootMessage(Throwable throwable) {
        Throwable current = throwable;
        while (current.getCause() != null && current.getCause() != current) {
            current = current.getCause();
        }
        return current.getMessage() == null ? current.getClass().getSimpleName() : current.getMessage();
    }

    @PreDestroy
    void shutdown() {
        executor.shutdownNow();
    }
}