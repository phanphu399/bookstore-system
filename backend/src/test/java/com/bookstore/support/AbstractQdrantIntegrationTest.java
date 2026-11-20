package com.bookstore.support;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;

/**
 * Nền tảng integration test có Qdrant thật (Testcontainers) bên cạnh PostgreSQL.
 * Kế thừa {@link AbstractIntegrationTest} để dùng chung datasource + HTTP helpers.
 */
public abstract class AbstractQdrantIntegrationTest extends AbstractIntegrationTest {

    protected static final GenericContainer<?> QDRANT =
            new GenericContainer<>(DockerImageName.parse("qdrant/qdrant:v1.14.1"))
                    .withExposedPorts(6333, 6334)
                    .waitingFor(Wait.forHttp("/readyz").forPort(6333).forStatusCode(200));

    static {
        QDRANT.start();
    }

    @DynamicPropertySource
    static void qdrantProps(DynamicPropertyRegistry registry) {
        registry.add("qdrant.enabled", () -> true);
        registry.add("qdrant.init-on-startup", () -> true);
        registry.add("qdrant.use-tls", () -> false);
        registry.add("qdrant.host", QDRANT::getHost);
        registry.add("qdrant.grpc-port", () -> QDRANT.getMappedPort(6334));
        registry.add("qdrant.http-port", () -> QDRANT.getMappedPort(6333));
        registry.add("qdrant.search.score-threshold", () -> 0.0);
    }
}
