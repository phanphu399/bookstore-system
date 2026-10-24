package com.bookstore.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Cấu hình AI (LLM + Embedding) — tất cả từ env, không hard-code key.
 *
 * <p>docs/11-embedding-design.md §7.
 */
@ConfigurationProperties(prefix = "ai")
public record AiProperties(
        Llm llm,
        Embedding embedding,
        Advisor advisor,
        RateLimit rateLimit
) {

    public AiProperties {
        llm = llm == null ? new Llm(null, null, null, null, null, null, null) : llm;
        embedding = embedding == null ? new Embedding(null, null, null, null, null, null, null) : embedding;
        advisor = advisor == null ? new Advisor(null, null, null) : advisor;
        rateLimit = rateLimit == null ? new RateLimit(null, null, null) : rateLimit;
    }

    public record Llm(
            String provider,
            String model,
            Double temperature,
            Long timeoutMs,
            Integer maxTokens,
            String apiKey,
            String baseUrl
    ) {
        public Llm {
            if (provider == null || provider.isBlank()) {
                provider = "fake";
            }
            if (model == null || model.isBlank()) {
                model = "gpt-4o-mini";
            }
            if (temperature == null) {
                temperature = 0.2;
            }
if (timeoutMs == null) {
                // Prompt ranking (23 candidates + phân tích so sánh) có thể mất 20–40s với flash-lite;
                // 15s là quá ngắn → timeout → RANKING_FAILED. Nới lên 45s.
                timeoutMs = 45000L;
            }
if (maxTokens == null || maxTokens <= 0) {
                maxTokens = 1500;
            }
        }
    }

    public record Embedding(
            String provider,
            String model,
            Integer dimension,
            Integer batchSize,
            Long cacheTtlMinutes,
            String apiKey,
            String baseUrl
    ) {
        public Embedding {
            if (provider == null || provider.isBlank()) {
                provider = "fake";
            }
            if (model == null || model.isBlank()) {
                model = "text-embedding-3-small";
            }
            if (dimension == null) {
                dimension = 1536;
            }
            if (batchSize == null) {
                batchSize = 96;
            }
            if (cacheTtlMinutes == null) {
                cacheTtlMinutes = 60L;
            }
        }
    }

    /** Tham số AI Book Advisor (docs/08 §4). */
    public record Advisor(
            Integer candidateTopK,
            Integer maxRecommendations,
            Integer maxQueryLength
    ) {
        public Advisor {
            if (candidateTopK == null || candidateTopK <= 0) {
                candidateTopK = 10;
            }
            if (maxRecommendations == null || maxRecommendations <= 0) {
                maxRecommendations = 5;
            }
            if (maxQueryLength == null || maxQueryLength <= 0) {
                maxQueryLength = 500;
            }
        }
    }

    /** Giới hạn tần suất gọi AI (docs/12 §6). */
    public record RateLimit(
            Boolean enabled,
            Integer perUserPerHour,
            Integer adminPerHour
    ) {
        public RateLimit {
            if (enabled == null) {
                enabled = true;
            }
            if (perUserPerHour == null || perUserPerHour <= 0) {
                perUserPerHour = 300;
            }
            if (adminPerHour == null || adminPerHour <= 0) {
                adminPerHour = 1000;
            }
        }
    }
}
