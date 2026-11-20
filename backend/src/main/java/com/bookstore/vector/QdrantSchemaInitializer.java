package com.bookstore.vector;

import com.bookstore.config.QdrantProperties;
import io.qdrant.client.QdrantClient;
import io.qdrant.client.grpc.Collections.Distance;
import io.qdrant.client.grpc.Collections.PayloadIndexParams;
import io.qdrant.client.grpc.Collections.PayloadSchemaType;
import io.qdrant.client.grpc.Collections.VectorParams;
import io.qdrant.client.grpc.Points.WriteOrderingType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Đảm bảo 2 collection (book_embeddings, document_embeddings) tồn tại + payload index
 * keyword/bool cho các field lọc (docs/10-qdrant-design.md §7,§11).
 *
 * <p>Chạy đồng bộ khi start ({@link ApplicationRunner}, chạy trước khi ứng dụng sẵn sàng phục vụ)
 * và kèm lịch retry self-heal: nếu Qdrant tạm mất kết nối lúc boot (bỏ lỡ cấp phát collection/index)
 * thì chu kỳ sau tự sửa, không cần redeploy.
 * Best-effort: lỗi chỉ log cảnh báo, không chặn core (AI không làm chết core — R14).
 */
@Component
@ConditionalOnProperty(name = "qdrant.enabled", havingValue = "true", matchIfMissing = true)
@ConditionalOnProperty(name = "qdrant.init-on-startup", havingValue = "true", matchIfMissing = false)
public class QdrantSchemaInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(QdrantSchemaInitializer.class);

    private static final long TIMEOUT_SECONDS = 10;

    private final QdrantClient client;
    private final QdrantProperties props;
    private final AtomicBoolean done = new AtomicBoolean(false);

    public QdrantSchemaInitializer(QdrantClient client, QdrantProperties props) {
        this.client = client;
        this.props = props;
    }

    @Override
    public void run(ApplicationArguments args) {
        ensureSchema();
    }

    @Scheduled(initialDelayString = "${qdrant.init-initial-delay-ms:5000}",
            fixedDelayString = "${qdrant.init-fixed-delay-ms:30000}")
    public void ensureSchema() {
        if (done.get()) {
            return;
        }
        try {
            ensureCollection(props.bookCollection(),
                    List.of("type", "bookId", "level", "categoryId"),
                    List.of("active", "deleted"));
            ensureCollection(props.documentCollection(),
                    List.of("type", "documentId", "bookId"),
                    List.of());
            log.info("Qdrant schema ok: collections [{}], [{}], dimension={}, distance={}",
                    props.bookCollection(), props.documentCollection(),
                    props.dimension(), props.distance());
            done.set(true);
        } catch (Exception ex) {
            log.warn("Qdrant schema chưa sẵn sàng, thử lại lần sau: {}", ex.getMessage());
        }
    }

    private void ensureCollection(String name, List<String> keywordFields, List<String> boolFields) throws Exception {
        boolean exists = client.collectionExistsAsync(name).get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        if (!exists) {
            Distance distance = toDistance(props.distance());
            VectorParams vectors = VectorParams.newBuilder()
                    .setSize(props.dimension())
                    .setDistance(distance)
                    .build();
            client.createCollectionAsync(name, vectors).get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            log.info("Collection '{}' created (dim={}, distance={})", name, props.dimension(), distance);
        }
        for (String field : keywordFields) {
            ensurePayloadIndex(name, field, PayloadSchemaType.Keyword);
        }
        for (String field : boolFields) {
            ensurePayloadIndex(name, field, PayloadSchemaType.Bool);
        }
    }

    private void ensurePayloadIndex(String name, String field, PayloadSchemaType type) {
        try {
            client.createPayloadIndexAsync(
                            name,
                            field,
                            type,
                            (PayloadIndexParams) null,
                            Boolean.TRUE,
                            (WriteOrderingType) null,
                            Duration.ofSeconds(TIMEOUT_SECONDS))
                    .get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (Exception ex) {
            if (ex.getMessage() != null
                    && ex.getMessage().toLowerCase().contains("already exist")) {
                log.debug("Payload index already exists: {}.{}", name, field);
            } else {
                log.warn("Payload index for '{}' in '{}' failed: {}", field, name, ex.getMessage());
            }
        }
    }

    private Distance toDistance(String value) {
        return switch (value == null ? "" : value.toUpperCase()) {
            case "EUCLID", "EUCLIDEAN" -> Distance.Euclid;
            case "DOT" -> Distance.Dot;
            default -> Distance.Cosine;
        };
    }
}