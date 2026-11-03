package com.bookstore.vector;

import com.bookstore.book.Book;
import com.bookstore.book.BookLevel;
import com.bookstore.config.QdrantProperties;
import io.qdrant.client.QdrantClient;
import io.qdrant.client.grpc.JsonWithInt.Value;
import io.qdrant.client.grpc.Points.Condition;
import io.qdrant.client.grpc.Points.FieldCondition;
import io.qdrant.client.grpc.Points.Filter;
import io.qdrant.client.grpc.Points.Match;
import io.qdrant.client.grpc.Points.PointId;
import io.qdrant.client.grpc.Points.PointStruct;
import io.qdrant.client.grpc.Points.RetrievedPoint;
import io.qdrant.client.grpc.Points.ScoredPoint;
import io.qdrant.client.grpc.Points.ScrollPoints;
import io.qdrant.client.grpc.Points.ScrollResponse;
import io.qdrant.client.grpc.Points.SearchPoints;
import io.qdrant.client.grpc.Points.Vector;
import io.qdrant.client.grpc.Points.Vectors;
import io.qdrant.client.grpc.Points.WithPayloadSelector;
import io.qdrant.client.grpc.Points.WithVectorsSelector;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Thao tác vector sách trên Qdrant (docs/10-qdrant-design.md §7): upsert/delete/search.
 *
 * <p>Point id = UUID của book nên upsert idempotent (REBUILD không tạo point trùng).
 * Payload chỉ chứa metadata phục vụ lọc/đối chiếu, KHÔNG phải nguồn dữ liệu chuẩn.
 */
@Component
@ConditionalOnProperty(name = "qdrant.enabled", havingValue = "true", matchIfMissing = true)
public class QdrantVectorStore {

    private static final long TIMEOUT_SECONDS = 10;
    private static final long SCROLL_TIMEOUT_SECONDS = 20;
    private static final int SCROLL_PAGE_SIZE = 1000;
    private static final String TYPE_BOOK = "BOOK";

    private final QdrantClient client;
    private final QdrantProperties props;

    public QdrantVectorStore(QdrantClient client, QdrantProperties props) {
        this.client = client;
        this.props = props;
    }

    /** Lọc metadata phía Qdrant (pre-filter trước khi PG lọc chuẩn). */
    public record BookFilter(UUID categoryId, BookLevel level) {
    }

    /** Một kết quả tìm kiếm vector. */
    public record Hit(UUID bookId, double score) {
    }

    public void upsertBook(Book book, float[] vector) {
        try {
            PointStruct point = PointStruct.newBuilder()
                    .setId(PointId.newBuilder().setUuid(book.getId().toString()))
                    .setVectors(Vectors.newBuilder()
                            .setVector(Vector.newBuilder().addAllData(toFloatList(vector))))
                    .putAllPayload(buildPayload(book))
                    .build();
            client.upsertAsync(props.bookCollection(), List.of(point))
                    .get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new VectorStoreException("Upsert vector bị ngắt cho book=" + book.getId(), ex);
        } catch (Exception ex) {
            throw new VectorStoreException("Upsert vector thất bại cho book=" + book.getId()
                    + ": " + ex.getMessage(), ex);
        }
    }

    /**
     * Bulk upsert nhiều sách cùng lúc lên Qdrant theo danh sách vector đã tính toán.
     */
    public void upsertBooks(List<Book> books, List<float[]> vectors) {
        if (books == null || books.isEmpty()) {
            return;
        }
        try {
            List<PointStruct> points = new ArrayList<>(books.size());
            for (int i = 0; i < books.size(); i++) {
                Book book = books.get(i);
                float[] vector = vectors.get(i);
                points.add(PointStruct.newBuilder()
                        .setId(PointId.newBuilder().setUuid(book.getId().toString()))
                        .setVectors(Vectors.newBuilder()
                                .setVector(Vector.newBuilder().addAllData(toFloatList(vector))))
                        .putAllPayload(buildPayload(book))
                        .build());
            }
            client.upsertAsync(props.bookCollection(), points)
                    .get(TIMEOUT_SECONDS * 2L, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new VectorStoreException("Bulk upsert vector bị ngắt", ex);
        } catch (Exception ex) {
            throw new VectorStoreException("Bulk upsert vector thất bại: " + ex.getMessage(), ex);
        }
    }

    public void deleteBook(UUID bookId) {
        try {
            client.deleteAsync(props.bookCollection(),
                            List.of(PointId.newBuilder().setUuid(bookId.toString()).build()))
                    .get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new VectorStoreException("Xoá vector bị ngắt cho book=" + bookId, ex);
        } catch (Exception ex) {
            throw new VectorStoreException("Xoá vector thất bại cho book=" + bookId
                    + ": " + ex.getMessage(), ex);
        }
    }

    public List<Hit> searchBooks(float[] vector, int limit, double scoreThreshold, BookFilter filter) {
        try {
            SearchPoints.Builder builder = SearchPoints.newBuilder()
                    .setCollectionName(props.bookCollection())
                    .addAllVector(toFloatList(vector))
                    .setLimit(limit)
                    .setWithPayload(WithPayloadSelector.newBuilder().setEnable(true).build());
            if (scoreThreshold > 0) {
                builder.setScoreThreshold((float) scoreThreshold);
            }
            Filter qdrantFilter = buildFilter(filter);
            if (qdrantFilter != null) {
                builder.setFilter(qdrantFilter);
            }
            List<ScoredPoint> scored = client.searchAsync(builder.build())
                    .get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            List<Hit> hits = new ArrayList<>(scored.size());
            for (ScoredPoint point : scored) {
                if (point.getId().getPointIdOptionsCase() == PointId.PointIdOptionsCase.UUID) {
                    hits.add(new Hit(UUID.fromString(point.getId().getUuid()), point.getScore()));
                }
            }
            return hits;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new VectorStoreException("Tìm kiếm vector bị ngắt.", ex);
        } catch (Exception ex) {
            throw new VectorStoreException("Tìm kiếm vector thất bại: " + ex.getMessage(), ex);
        }
    }

    /**
     * Tập id sách hiện đang có vector trong collection (đối chiếu cho re-index và
     * số "sách mới chưa đưa vào vector" — xem {@link FastVectorReindexService#pendingStatus()}).
     *
     * <p>Đọc theo point id (UUID nếu upsert bởi app) và payload {@code bookId}; point id số
     * (offset nội bộ) được bỏ qua. Scroll phân trang theo {@code next_page_offset}.
     */
    public Set<UUID> bookIds() {
        Set<UUID> ids = new HashSet<>();
        try {
            PointId offset = null;
            while (true) {
                ScrollPoints.Builder scroll = ScrollPoints.newBuilder()
                        .setCollectionName(props.bookCollection())
                        .setLimit(SCROLL_PAGE_SIZE)
                        .setWithVectors(WithVectorsSelector.newBuilder().setEnable(false))
                        .setWithPayload(WithPayloadSelector.newBuilder().setEnable(true));
                if (offset != null) {
                    scroll.setOffset(offset);
                }
                ScrollResponse response = client.scrollAsync(scroll.build())
                        .get(SCROLL_TIMEOUT_SECONDS, TimeUnit.SECONDS);
                int count = response.getResultCount();
                if (count == 0) {
                    break;
                }
                for (int i = 0; i < count; i++) {
                    UUID bookId = resolveBookId(response.getResult(i));
                    if (bookId != null) {
                        ids.add(bookId);
                    }
                }
                if (!response.hasNextPageOffset()) {
                    break;
                }
                offset = response.getNextPageOffset();
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new VectorStoreException("Đọc danh sách vector bị ngắt.", ex);
        } catch (Exception ex) {
            throw new VectorStoreException("Đọc danh sách vector thất bại: " + ex.getMessage(), ex);
        }
        return ids;
    }

    private UUID resolveBookId(RetrievedPoint point) {
        if (point.getPayloadOrDefault("bookId", Value.getDefaultInstance()).hasStringValue()) {
            String fromPayload = point.getPayloadOrDefault("bookId", Value.getDefaultInstance()).getStringValue();
            if (!fromPayload.isBlank()) {
                return UUID.fromString(fromPayload);
            }
        }
        PointId pid = point.getId();
        if (pid.hasUuid()) {
            return UUID.fromString(pid.getUuid());
        }
        return null;
    }

    private Filter buildFilter(BookFilter filter) {
        List<Condition> must = new ArrayList<>();
        must.add(keywordCondition("type", TYPE_BOOK));
        must.add(booleanCondition("active", true));
        must.add(booleanCondition("deleted", false));
        if (filter != null) {
            if (filter.categoryId() != null) {
                must.add(keywordCondition("categoryId", filter.categoryId().toString()));
            }
            if (filter.level() != null) {
                must.add(keywordCondition("level", filter.level().name()));
            }
        }
        return Filter.newBuilder().addAllMust(must).build();
    }

    private Condition keywordCondition(String key, String value) {
        return Condition.newBuilder()
                .setField(FieldCondition.newBuilder()
                        .setKey(key)
                        .setMatch(Match.newBuilder().setKeyword(value)))
                .build();
    }

    private Condition booleanCondition(String key, boolean value) {
        return Condition.newBuilder()
                .setField(FieldCondition.newBuilder()
                        .setKey(key)
                        .setMatch(Match.newBuilder().setBoolean(value)))
                .build();
    }

    private Map<String, Value> buildPayload(Book book) {
        Map<String, Value> payload = new LinkedHashMap<>();
        payload.put("type", stringValue(TYPE_BOOK));
        payload.put("bookId", stringValue(book.getId().toString()));
        payload.put("title", stringValue(book.getTitle()));
        payload.put("active", Value.newBuilder().setBoolValue(book.isActive()).build());
        payload.put("deleted", Value.newBuilder().setBoolValue(book.isDeleted()).build());
        payload.put("embeddingVersion", Value.newBuilder().setIntegerValue(book.getEmbeddingVersion()).build());
        if (book.getAuthor() != null) {
            payload.put("author", stringValue(book.getAuthor().getName()));
        }
        if (book.getCategory() != null) {
            payload.put("categoryId", stringValue(book.getCategory().getId().toString()));
            payload.put("category", stringValue(book.getCategory().getName()));
        }
        if (book.getLevel() != null) {
            payload.put("level", stringValue(book.getLevel().name()));
        }
        return payload;
    }

    private Value stringValue(String value) {
        return Value.newBuilder().setStringValue(value == null ? "" : value).build();
    }

    private List<Float> toFloatList(float[] vector) {
        List<Float> values = new ArrayList<>(vector.length);
        for (float value : vector) {
            values.add(value);
        }
        return values;
    }
}
