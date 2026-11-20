package com.bookstore.vector;

import com.bookstore.config.QdrantProperties;
import io.qdrant.client.QdrantClient;
import io.qdrant.client.QdrantGrpcClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Tạo {@link QdrantClient} (gRPC) từ config — docs/10-qdrant-design.md §11.
 *
 * <p>Client lazy: không kết nối tại thời điểm tạo bean nên app vẫn khởi động
 * khi Qdrant tạm downtime (R14 — AI không giết core).
 */
@Configuration
@ConditionalOnProperty(name = "qdrant.enabled", havingValue = "true", matchIfMissing = true)
public class QdrantClientFactory {

    private static final Logger log = LoggerFactory.getLogger(QdrantClientFactory.class);

    @Bean(destroyMethod = "close")
    QdrantClient qdrantClient(QdrantProperties props) {
        // checkCompatibility=false: bỏ RPC "lấy server version" ngay lúc tạo bean
        // (không kết nối mạng khi startup; compat check không bắt buộc)
        QdrantGrpcClient.Builder builder =
                QdrantGrpcClient.newBuilder(props.host(), props.grpcPort(), props.useTls(), false);
        if (props.apiKey() != null && !props.apiKey().isBlank()) {
            builder.withApiKey(props.apiKey());
        }
        QdrantGrpcClient grpcClient = builder.build();
        QdrantClient client = new QdrantClient(grpcClient);
        log.info("Qdrant client created -> host={} grpcPort={} useTls={} hasApiKey={} (enabled={})",
                props.host(), props.grpcPort(), props.useTls(),
                (props.apiKey() != null && !props.apiKey().isBlank()), props.enabled());
        return client;
    }
}