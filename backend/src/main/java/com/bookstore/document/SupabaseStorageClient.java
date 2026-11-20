package com.bookstore.document;

import com.bookstore.config.DocumentProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

/**
 * Supabase Storage (REST {@code /storage/v1}) làm nguồn lưu bền vững cho PDF.
 *
 * <p>Lý do: nền tảng deploy dùng đĩa ephemeral (Render) xoá sạch mọi tệp sau mỗi lần
 * deploy, khiến tài liệu không còn file gốc để trích xuất lại. Bucket mặc định
 * {@code documents} được tạo tự động (private) khi khởi động.
 *
 * <p>Chỉ hoạt động khi có {@code SUPABASE_URL} + {@code SUPABASE_SERVICE_ROLE_KEY};
 * thiếu thì client tự tắt và hệ thống rơi về đĩa local.
 */
@Component
public class SupabaseStorageClient {

    private static final Logger log = LoggerFactory.getLogger(SupabaseStorageClient.class);
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration READ_TIMEOUT = Duration.ofSeconds(120);
    private static final int LIST_LIMIT = 1000;

    private final DocumentProperties properties;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;
    private final String baseUrl;
    private final String bucket;
    private final String apiKey;

    public SupabaseStorageClient(DocumentProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.baseUrl = stripTrailingSlash(properties.supabaseUrl());
        this.bucket = properties.supabaseBucket();
        this.apiKey = properties.supabaseServiceRoleKey();
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(CONNECT_TIMEOUT);
        factory.setReadTimeout(READ_TIMEOUT);
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    public boolean enabled() {
        return properties.supabaseEnabled();
    }

    /** Tạo bucket nếu chưa có (bỏ qua lỗi "đã tồn tại"). Lỗi khác chỉ ghi log, không chặn app. */
    public void ensureBucket() {
        if (!enabled()) {
            return;
        }
        try {
            restClient.post()
                    .uri(baseUrl + "/storage/v1/bucket")
                    .headers(this::authHeaders)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("{\"id\":\"" + jsonEscape(bucket) + "\",\"name\":\"" + jsonEscape(bucket)
                            + "\",\"public\":false}")
                    .retrieve()
                    .toBodilessEntity();
            log.info("Đã tạo Supabase Storage bucket '{}' cho tài liệu PDF.", bucket);
        } catch (RestClientResponseException ex) {
            if (isDuplicateBucket(ex)) {
                log.debug("Supabase Storage bucket '{}' đã tồn tại.", bucket);
            } else {
                log.warn("Không tạo được Supabase Storage bucket '{}': HTTP {} {}",
                        bucket, ex.getStatusCode().value(), ex.getResponseBodyAsString());
            }
        } catch (Exception ex) {
            log.warn("Không tạo được Supabase Storage bucket '{}': {}", bucket, ex.getMessage());
        }
    }

    /** Ghi đè object (x-upsert) — nội dung PDF luôn gắn với storage key = documentId.pdf. */
    public void upload(String storageKey, byte[] content) {
        requireEnabled();
        try {
            restClient.post()
                    .uri(objectUri(storageKey))
                    .headers(headers -> {
                        authHeaders(headers);
                        headers.set("x-upsert", "true");
                    })
                    .contentType(MediaType.APPLICATION_PDF)
                    .body(content)
                    .retrieve()
                    .toBodilessEntity();
            log.debug("Đã lưu PDF lên Supabase Storage: {}", storageKey);
        } catch (RestClientResponseException ex) {
            throw new DocumentProcessingException("Supabase Storage từ chối lưu PDF (HTTP "
                    + ex.getStatusCode().value() + "): " + truncate(ex.getResponseBodyAsString()), ex);
        } catch (Exception ex) {
            throw new DocumentProcessingException("Không lưu được PDF lên Supabase Storage: " + ex.getMessage(), ex);
        }
    }

    /** Đọc PDF; {@link Optional#empty()} khi object không tồn tại trong bucket. */
    public Optional<byte[]> download(String storageKey) {
        requireEnabled();
        try {
            byte[] body = restClient.get()
                    .uri(objectUri(storageKey))
                    .headers(this::authHeaders)
                    .retrieve()
                    .body(byte[].class);
            return Optional.ofNullable(body);
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) {
                return Optional.empty();
            }
            throw new DocumentProcessingException("Supabase Storage lỗi khi đọc PDF (HTTP "
                    + ex.getStatusCode().value() + "): " + truncate(ex.getResponseBodyAsString()), ex);
        }
    }

    /** Danh sách key đang có trong bucket (một lần gọi cho cả trang danh sách tài liệu). */
    public Set<String> listKeys() {
        requireEnabled();
        try {
            String json = restClient.get()
                    .uri(baseUrl + "/storage/v1/object/list/" + encode(bucket) + "?limit=" + LIST_LIMIT)
                    .headers(this::authHeaders)
                    .retrieve()
                    .body(String.class);
            if (json == null || json.isBlank()) {
                return Set.of();
            }
            return parseKeys(json, objectMapper);
        } catch (Exception ex) {
            log.warn("Không liệt kê được object trong Supabase Storage bucket '{}': {}", bucket, ex.getMessage());
            return Set.of();
        }
    }

    /** Xoá object (bỏ qua 404). */
    public void delete(String storageKey) {
        requireEnabled();
        try {
            restClient.delete()
                    .uri(objectUri(storageKey))
                    .headers(this::authHeaders)
                    .retrieve()
                    .toBodilessEntity();
            log.debug("Đã xoá PDF khỏi Supabase Storage: {}", storageKey);
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() != 404) {
                log.warn("Xoá PDF trên Supabase Storage thất bại (HTTP {}): {}",
                        ex.getStatusCode().value(), storageKey);
            }
        } catch (Exception ex) {
            log.warn("Xoá PDF trên Supabase Storage thất bại: {}", ex.getMessage());
        }
    }

    private void requireEnabled() {
        if (!enabled()) {
            throw new DocumentProcessingException(
                    "Supabase Storage chưa được cấu hình (thiếu SUPABASE_URL hoặc SUPABASE_SERVICE_ROLE_KEY).");
        }
    }

    private void authHeaders(HttpHeaders headers) {
        headers.set("Authorization", "Bearer " + apiKey);
        headers.set("apikey", apiKey);
    }

    private String objectUri(String storageKey) {
        return baseUrl + "/storage/v1/object/" + encode(bucket) + "/" + encode(storageKey);
    }

    private static boolean isDuplicateBucket(RestClientResponseException ex) {
        String body = ex.getResponseBodyAsString();
        return ex.getStatusCode().value() == 409
                || (body != null && body.toLowerCase().contains("already_exists"))
                || (body != null && body.toLowerCase().contains("duplicate"));
    }

    private static String stripTrailingSlash(String value) {
        String result = value == null ? "" : value.trim();
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }

    private static String encode(String segment) {
        return URLEncoder.encode(segment, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String jsonEscape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static String truncate(String value) {
        if (value == null) {
            return "";
        }
        return value.length() <= 200 ? value : value.substring(0, 200);
    }

    /** Dùng cho kiểm thử: parse danh sách key mà không cần gọi mạng. */
    static Set<String> parseKeys(String json, ObjectMapper objectMapper) {
        Set<String> keys = new HashSet<>();
        try {
            JsonNode root = objectMapper.readTree(json == null ? "" : json);
            if (root.isArray()) {
                for (JsonNode node : root) {
                    JsonNode name = node.get("name");
                    if (name != null && !name.asText().isBlank()) {
                        keys.add(name.asText());
                    }
                }
            }
        } catch (IOException | RuntimeException ex) {
            throw new DocumentProcessingException("Phản hồi danh sách object Supabase Storage không hợp lệ: "
                    + ex.getMessage(), ex);
        }
        return keys;
    }
}
