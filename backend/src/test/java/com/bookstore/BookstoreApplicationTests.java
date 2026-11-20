package com.bookstore;

import com.bookstore.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;

/** Smoke test: context Spring Boot khởi tạo được với PostgreSQL thật (Testcontainers) + Flyway. */
class BookstoreApplicationTests extends AbstractIntegrationTest {

    @Test
    void contextLoads() {
        // nếu context tạo được, ngầm chứng minh wiring cấu hình + migrations V1..V7 đúng
    }
}