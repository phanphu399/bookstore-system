package com.bookstore.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.Arrays;

/**
 * Cảnh báo lúc khởi động khi hệ thống đang chạy AI "giả lập" (deterministic, không gọi
 * OpenAI) hoặc JWT secret là secret mặc định của dev — ngoài profile local/test.
 *
 * <p>Chỉ đăng nhật log WARN, không thay đổi hành vi runtime. Mục tiêu: cảnh báo sớm khi
 * deploy lỡ đang dùng AI rule-based/secret đoán được mà tưởng là thật.
 */
@Component
public class AiDeploymentGuard {

    private static final Logger log = LoggerFactory.getLogger(AiDeploymentGuard.class);

    private static final String DEV_JWT_SECRET =
            "local-dev-only-jwt-secret-do-not-use-in-production-0123456789";

    public AiDeploymentGuard(
            Environment environment,
            @Value("${ai.llm.provider:fake}") String llmProvider,
            @Value("${ai.embedding.provider:fake}") String embeddingProvider,
            @Value("${jwt.secret:}") String jwtSecret) {
        boolean sandbox = isSandboxProfile(environment);
        if (!sandbox && ("fake".equalsIgnoreCase(llmProvider) || "fake".equalsIgnoreCase(embeddingProvider))) {
            log.warn("AI_DEPLOYMENT_GUARD: ai.llm.provider='{}', ai.embedding.provider='{}' — "
                    + "đang chạy AI GIẢ LẬP (deterministic, KHÔNG phải LLM thật). Đặt OPENAI_API_KEY "
                    + "và AI_LLM_PROVIDER=openai để bật AI thật cho môi trường này.", llmProvider, embeddingProvider);
        }
        if (!sandbox && DEV_JWT_SECRET.equals(jwtSecret)) {
            log.warn("AI_DEPLOYMENT_GUARD: JWT_SECRET đang dùng secret mặc định của dev — "
                    + "token có thể bị giả mạo. Đặt JWT_SECRET >= 32 ký tự ngẫu nhiên cho môi trường này.");
        }
    }

    private boolean isSandboxProfile(Environment environment) {
        String[] profiles = environment.getActiveProfiles();
        return Arrays.stream(profiles)
                .anyMatch(p -> "local".equalsIgnoreCase(p) || "test".equalsIgnoreCase(p));
    }
}