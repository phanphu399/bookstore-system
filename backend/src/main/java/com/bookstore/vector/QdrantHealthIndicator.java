package com.bookstore.vector;

import com.bookstore.config.QdrantProperties;
import io.qdrant.client.QdrantClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * Health indicator riêng cho Qdrant (expose qua /actuator/health/qdrant).
 *
 * <p>docs/10-qdrant-design.md §12. Qdrant down → health DOWN nhưng KHÔNG ảnh hưởng
 * các health khác của core (R14).
 */
@Component
public class QdrantHealthIndicator implements HealthIndicator {

    private final ObjectProvider<QdrantClient> clientProvider;
    private final QdrantProperties props;

    public QdrantHealthIndicator(ObjectProvider<QdrantClient> clientProvider, QdrantProperties props) {
        this.clientProvider = clientProvider;
        this.props = props;
    }

    @Override
    public Health health() {
        QdrantClient client = clientProvider.getIfAvailable();
        if (client == null) {
            // Khi qdrant.enabled=false (VD: profile test/offline), không trả DOWN để tránh kéo /actuator/health thành 503.
            return Health.unknown().withDetail("reason", "qdrant.enabled=false").build();
        }
        try {
            var collections = client.listCollectionsAsync().get(5, TimeUnit.SECONDS);
            String[] names = collections.stream().map(Object::toString).toArray(String[]::new);
            return Health.up()
                    .withDetail("host", props.host())
                    .withDetail("collection", names.length == 0
                            ? "none (init-on-startup chưa chạy)" : String.join(",", names))
                    .build();
        } catch (Exception ex) {
            return Health.down()
                    .withDetail("host", props.host())
                    .withDetail("error", ex.getClass().getSimpleName())
                    .build();
        }
    }
}