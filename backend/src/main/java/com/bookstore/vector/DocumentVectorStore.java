package com.bookstore.vector;

import com.bookstore.config.QdrantProperties;
import com.bookstore.document.Document;
import com.bookstore.document.DocumentChunk;
import io.qdrant.client.QdrantClient;
import io.qdrant.client.grpc.JsonWithInt.Value;
import io.qdrant.client.grpc.Points.Condition;
import io.qdrant.client.grpc.Points.FieldCondition;
import io.qdrant.client.grpc.Points.Filter;
import io.qdrant.client.grpc.Points.Match;
import io.qdrant.client.grpc.Points.PointId;
import io.qdrant.client.grpc.Points.PointStruct;
import io.qdrant.client.grpc.Points.ScoredPoint;
import io.qdrant.client.grpc.Points.SearchPoints;
import io.qdrant.client.grpc.Points.Vector;
import io.qdrant.client.grpc.Points.Vectors;
import io.qdrant.client.grpc.Points.WithPayloadSelector;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Thao tác vector chunk tài liệu trên Qdrant — collection {@code document_embeddings}
 * (docs/09-rag-design.md §2.6, docs/10-qdrant-design.md §7).
 *
 * <p>Point id là UUID xác định sinh từ (documentId, chunkIndex) nên reindex với cùng
 * một chunk cho kết quả upsert idempotent (không nhân bản vector). Payload chỉ chứa
 * metadata để lọc/đối chiếu — KHÔNG chứa nội dung văn bản (PostgreSQL là nguồn chuẩn).
 */
@Component
@ConditionalOnProperty(name = "qdrant.enabled", havingValue = "true", matchIfMissing = true)
public class DocumentVectorStore {

    private static final long TIMEOUT_SECONDS = 30;
    private static final String TYPE_BOOK_DOCUMENT = "BOOK_DOCUMENT";

    private final QdrantClient client;
    private final QdrantProperties props;

    public DocumentVectorStore(QdrantClient client, QdrantProperties props) {
        this.client = client;
        this.props = props;
    }

    /** Một kết quả tìm kiếm chunk tài liệu (metadata đọc từ payload Qdrant). */
    public record Hit(UUID documentId, UUID bookId, int page, int chunkIndex, double score) {
    }

    public void upsertChunks(Document document, int embeddingVersion, List<DocumentChunk> chunks, List<float[]> vectors) {
        try {
            List<PointStruct> points = new ArrayList<>(chunks.size());
            for (int i = 0; i < chunks.size(); i++) {
                DocumentChunk chunk = chunks.get(i);
                points.add(PointStruct.newBuilder()
                        .setId(PointId.newBuilder().setUuid(pointId(document.getId(), chunk.getChunkIndex()).toString()))
                        .setVectors(Vectors.newBuilder()
                                .setVector(Vector.newBuilder().addAllData(toFloatList(vectors.get(i)))))
                        .putAllPayload(buildPayload(document, chunk, embeddingVersion))
                        .build());
            }
            client.upsertAsync(props.documentCollection(), points).get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new VectorStoreException("Upsert vector tài liệu bị ngắt cho document=" + document.getId(), ex);
        } catch (Exception ex) {
            throw new VectorStoreException("Upsert vector tài liệu thất bại cho document=" + document.getId()
                    + ": " + ex.getMessage(), ex);
        }
    }

    /** Xoá toàn bộ vector của một tài liệu (theo payload documentId) — dùng khi xoá/reindex. */
    public void deleteByDocumentId(UUID documentId) {
        try {
            Filter filter = Filter.newBuilder()
                    .addMust(keywordCondition("type", TYPE_BOOK_DOCUMENT))
                    .addMust(keywordCondition("documentId", documentId.toString()))
                    .build();
            client.deleteAsync(props.documentCollection(), filter).get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new VectorStoreException("Xoá vector tài liệu bị ngắt cho document=" + documentId, ex);
        } catch (Exception ex) {
            throw new VectorStoreException("Xoá vector tài liệu thất bại cho document=" + documentId
                    + ": " + ex.getMessage(), ex);
        }
    }

    /** Tìm chunk gần nhất. Có thể lọc theo book/document trước khi đồng bộ với PG. */
    public List<Hit> searchChunks(float[] vector, int limit, double scoreThreshold, UUID bookId, UUID documentId) {
        try {
            SearchPoints.Builder builder = SearchPoints.newBuilder()
                    .setCollectionName(props.documentCollection())
                    .addAllVector(toFloatList(vector))
                    .setLimit(limit)
                    .setWithPayload(WithPayloadSelector.newBuilder().setEnable(true).build());
            if (scoreThreshold > 0) {
                builder.setScoreThreshold((float) scoreThreshold);
            }
            builder.setFilter(buildFilter(bookId, documentId));
            List<ScoredPoint> scored = client.searchAsync(builder.build()).get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            List<Hit> hits = new ArrayList<>(scored.size());
            for (ScoredPoint point : scored) {
                Map<String, Value> payload = point.getPayloadMap();
                if (payload.containsKey("documentId") && payload.containsKey("bookId")) {
                    hits.add(new Hit(
                            UUID.fromString(payload.get("documentId").getStringValue()),
                            UUID.fromString(payload.get("bookId").getStringValue()),
                            (int) payload.get("page").getIntegerValue(),
                            (int) payload.get("chunkIndex").getIntegerValue(),
                            point.getScore()));
                }
            }
            return hits;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new VectorStoreException("Tìm kiếm vector tài liệu bị ngắt.", ex);
        } catch (Exception ex) {
            throw new VectorStoreException("Tìm kiếm vector tài liệu thất bại: " + ex.getMessage(), ex);
        }
    }

    private Filter buildFilter(UUID bookId, UUID documentId) {
        Filter.Builder filter = Filter.newBuilder();
        filter.addMust(keywordCondition("type", TYPE_BOOK_DOCUMENT));
        if (documentId != null) {
            filter.addMust(keywordCondition("documentId", documentId.toString()));
        }
        if (bookId != null) {
            filter.addMust(keywordCondition("bookId", bookId.toString()));
        }
        return filter.build();
    }

    private static Condition keywordCondition(String key, String value) {
        return Condition.newBuilder()
                .setField(FieldCondition.newBuilder()
                        .setKey(key)
                        .setMatch(Match.newBuilder().setKeyword(value)))
                .build();
    }

    private Map<String, Value> buildPayload(Document document, DocumentChunk chunk, int embeddingVersion) {
        Map<String, Value> payload = new LinkedHashMap<>();
        payload.put("type", stringValue(TYPE_BOOK_DOCUMENT));
        payload.put("documentId", stringValue(document.getId().toString()));
        payload.put("bookId", stringValue(document.getBookId().toString()));
        payload.put("page", Value.newBuilder().setIntegerValue(chunk.getPageNumber()).build());
        payload.put("chunkIndex", Value.newBuilder().setIntegerValue(chunk.getChunkIndex()).build());
        payload.put("embeddingVersion", Value.newBuilder().setIntegerValue(embeddingVersion).build());
        payload.put("title", stringValue(document.getOriginalName()));
        return payload;
    }

    private static Value stringValue(String value) {
        return Value.newBuilder().setStringValue(value == null ? "" : value).build();
    }

    public static UUID pointId(UUID documentId, int chunkIndex) {
        return UUID.nameUUIDFromBytes(
                ("document:" + documentId + ":chunk:" + chunkIndex).getBytes(StandardCharsets.UTF_8));
    }

    private static List<Float> toFloatList(float[] vector) {
        List<Float> values = new ArrayList<>(vector.length);
        for (float value : vector) {
            values.add(value);
        }
        return values;
    }
}