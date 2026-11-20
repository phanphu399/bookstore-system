package com.bookstore.support;

import com.bookstore.notification.EmailSender;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.Map;

/**
 * Nền tảng integration test: PostgreSQL 16 (Testcontainers) + Flyway chạy thật
 * (kiểm chứng V1..V7), web server ngẫu nhiên, gọi API qua TestRestTemplate.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Testcontainers
public abstract class AbstractIntegrationTest {

    protected static final PostgreSQLContainer<?> POSTGRES =
            new PostgreSQLContainer<>("postgres:16-alpine")
                    .withDatabaseName("bookstore_test")
                    .withUsername("bookstore")
                    .withPassword("bookstore_test");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void datasourceProps(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
    }

    @Autowired
    protected TestRestTemplate rest;

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected org.springframework.jdbc.core.JdbcTemplate jdbc;

    @Autowired
    protected EmailSender emailSender;

    // ------------------------------------------------------ HTTP helpers

    protected HttpHeaders jsonHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }

    protected HttpHeaders bearer(String token) {
        HttpHeaders headers = jsonHeaders();
        headers.setBearerAuth(token);
        return headers;
    }

    protected JsonNode json(ResponseEntity<String> response) {
        try {
            return response.getBody() == null || response.getBody().isBlank()
                    ? objectMapper.createObjectNode()
                    : objectMapper.readTree(response.getBody());
        } catch (Exception e) {
            throw new IllegalStateException("Không parse được JSON: " + response.getBody(), e);
        }
    }

    protected ResponseEntity<String> post(String path, Object body, String token) {
        HttpHeaders headers = token == null ? jsonHeaders() : bearer(token);
        return rest.postForEntity(path, new HttpEntity<>(body, headers), String.class);
    }

    protected ResponseEntity<String> patch(String path, Object body, String token) {
        HttpHeaders headers = token == null ? jsonHeaders() : bearer(token);
        return rest.exchange(path, HttpMethod.PATCH, new HttpEntity<>(body, headers), String.class);
    }

    protected ResponseEntity<String> put(String path, Object body, String token) {
        HttpHeaders headers = token == null ? jsonHeaders() : bearer(token);
        return rest.exchange(path, HttpMethod.PUT, new HttpEntity<>(body, headers), String.class);
    }

    protected ResponseEntity<String> get(String path, String token) {
        HttpHeaders headers = token == null ? jsonHeaders() : bearer(token);
        return rest.exchange(path, HttpMethod.GET, new HttpEntity<>(headers), String.class);
    }

    protected ResponseEntity<String> delete(String path, String token) {
        HttpHeaders headers = token == null ? jsonHeaders() : bearer(token);
        return rest.exchange(path, HttpMethod.DELETE, new HttpEntity<>(headers), String.class);
    }

    /**
     * Gửi một file lên API (multipart/form-data).
     *
     * <p>Phải ghi đè {@code getFilename()}: {@link ByteArrayResource} mặc định trả
     * {@code null} và Spring sẽ coi đó là field form bình thường chứ không phải file,
     * khiến {@code @RequestParam MultipartFile} không nhận được gì.
     */
    protected ResponseEntity<String> postMultipart(String path, String partName, String filename,
                                                   byte[] content, String token) {
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add(partName, new ByteArrayResource(content) {
            @Override
            public String getFilename() {
                return filename;
            }
        });
        HttpHeaders headers = token == null ? new HttpHeaders() : bearer(token);
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        return rest.exchange(path, HttpMethod.POST, new HttpEntity<>(body, headers), String.class);
    }

    /**
     * Đăng ký (yêu cầu mã OTP gửi về email — lấy từ mailbox của profile test) → đăng nhập.
     * Bắt buộc vì chính sách hiện tại yêu cầu chứng minh email thật bằng OTP trước khi tạo tài khoản.
     */
    protected String registerAndGetToken(String email, String password, String fullName) {
        registerRaw(email, password, fullName);
        return loginAndGetToken(email, password);
    }

    /** Đăng ký tài khoản mới: gửi mã OTP → lấy mã từ mailbox → register (không tự đăng nhập). */
    protected void registerRaw(String email, String password, String fullName) {
        ResponseEntity<String> otpResp = post("/api/auth/send-register-otp",
                Map.of("email", email), null);
        if (!otpResp.getStatusCode().is2xxSuccessful()) {
            throw new IllegalStateException("Gửi mã OTP thất bại: " + otpResp.getBody());
        }
        String otpCode = emailSender.latestOtpCodeFor(email)
                .orElseThrow(() -> new IllegalStateException("Không nhận được mã OTP cho " + email
                        + ". Body đã gửi: " + emailSender.sentTo(email)));
        ResponseEntity<String> response = post("/api/auth/register", Map.of(
                "email", email, "password", password, "fullName", fullName, "otpCode", otpCode), null);
        if (!response.getStatusCode().is2xxSuccessful()) {
            throw new IllegalStateException("Đăng ký thất bại: " + response.getBody());
        }
    }

    protected String loginAndGetToken(String email, String password) {
        ResponseEntity<String> response = post("/api/auth/login",
                Map.of("email", email, "password", password), null);
        if (!response.getStatusCode().is2xxSuccessful()) {
            throw new IllegalStateException("Đăng nhập thất bại: " + response.getBody());
        }
        return json(response).get("accessToken").asText();
    }

    protected String adminToken() {
        return loginAndGetToken("admin@bookstore.dev", "Admin@123456");
    }

    protected String uniqueEmail(String prefix) {
        return prefix + "-" + java.util.UUID.randomUUID().toString().substring(0, 8) + "@test.dev";
    }
}
