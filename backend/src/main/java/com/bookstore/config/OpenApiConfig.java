package com.bookstore.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * OpenAPI / Swagger UI cho API — docs/07-api-design.md.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI bookstoreOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Smart Book Commerce AI API")
                        .description("Web bán sách tích hợp AI tư vấn sách (Modular Monolith). "
                                + "Chi tiết thiết kế trong docs/07-api-design.md.")
                        .version("v1.0")
                        .license(new License().name("Academic project")))
                .servers(List.of(
                        new Server().url("http://localhost:8081").description("Local dev")));
    }
}