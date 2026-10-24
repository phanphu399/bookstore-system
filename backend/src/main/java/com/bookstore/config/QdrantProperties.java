package com.bookstore.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Cấu hình Qdrant — một nơi duy nhất (không hard-code rải rác).
 *
 * <p>docs/10-qdrant-design.md §2. Gồm 2 collection: book_embeddings, document_embeddings.
 */
@ConfigurationProperties(prefix = "qdrant")
public record QdrantProperties(
        boolean enabled,
        String host,
        Integer grpcPort,
        Integer httpPort,
        String apiKey,
        String bookCollection,
        String documentCollection,
        Integer dimension,
        String distance,
        String embeddingModel,
        boolean initOnStartup,
        boolean useTls,
        Search search
) {

    public record Search(
            Integer bookTopK,
            Integer documentTopK,
            Double scoreThreshold
    ) {
        public Search {
            if (bookTopK == null) {
                bookTopK = 10;
            }
            if (documentTopK == null) {
                documentTopK = 4;
            }
            if (scoreThreshold == null) {
                scoreThreshold = 0.5;
            }
        }
    }

    public QdrantProperties {
        if (host == null || host.isBlank()) {
            host = "localhost";
        }
        if (grpcPort == null) {
            grpcPort = 6334;
        }
        if (httpPort == null) {
            httpPort = 6333;
        }
        if (bookCollection == null || bookCollection.isBlank()) {
            bookCollection = "book_embeddings";
        }
        if (documentCollection == null || documentCollection.isBlank()) {
            documentCollection = "document_embeddings";
        }
        if (dimension == null) {
            dimension = 1536;
        }
        if (distance == null || distance.isBlank()) {
            distance = "COSINE";
        }
        if (embeddingModel == null || embeddingModel.isBlank()) {
            embeddingModel = "text-embedding-3-small";
        }
    }
}