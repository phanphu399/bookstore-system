package com.bookstore.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Cấu hình PDF RAG (docs/09-rag-design.md §2.3) — từ env, không hard-code.
 */
@ConfigurationProperties(prefix = "ai.rag")
public record RagProperties(
        Integer topK,
        Double scoreThreshold,
        Integer chunkSize,
        Integer chunkOverlap,
        Integer maxContextChars,
        Integer maxQuestionLength,
        Integer embeddingTimeoutSeconds,
        Boolean hybridEnabled,
        Integer maxChunksPerDocument
) {
    public RagProperties {
        if (topK == null || topK <= 0) {
            topK = 6;
        }
        if (scoreThreshold == null) {
            scoreThreshold = 0.5;
        }
        if (chunkSize == null || chunkSize <= 32) {
            chunkSize = 700;
        }
        if (chunkOverlap == null || chunkOverlap < 0) {
            chunkOverlap = 100;
        }
        if (maxContextChars == null || maxContextChars <= 0) {
            maxContextChars = 6000;
        }
        if (maxQuestionLength == null || maxQuestionLength <= 0) {
            maxQuestionLength = 500;
        }
        if (embeddingTimeoutSeconds == null || embeddingTimeoutSeconds <= 0) {
            embeddingTimeoutSeconds = 60;
        }
        if (hybridEnabled == null) {
            hybridEnabled = true;
        }
        if (maxChunksPerDocument == null || maxChunksPerDocument <= 0) {
            maxChunksPerDocument = 2;
        }
    }

    public Duration embeddingTimeout() {
        return Duration.ofSeconds(embeddingTimeoutSeconds);
    }
}