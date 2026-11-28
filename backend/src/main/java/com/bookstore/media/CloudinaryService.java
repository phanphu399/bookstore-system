package com.bookstore.media;

import com.bookstore.common.exception.BadRequestException;
import com.bookstore.config.CloudinaryProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Tích hợp Cloudinary REST API (upload ảnh qua backend + dọn ảnh cũ theo folder sở hữu).
 */
@Service
public class CloudinaryService {

    private static final Logger log = LoggerFactory.getLogger(CloudinaryService.class);
    private static final String CLOUDINARY_API_BASE = "https://api.cloudinary.com/v1_1";
    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "image/jpeg", "image/jpg", "image/png", "image/webp"
    );

    private final CloudinaryProperties properties;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    public CloudinaryService(CloudinaryProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(10));
        factory.setReadTimeout(Duration.ofSeconds(30));
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    public boolean isEnabled() {
        return properties.enabled();
    }

    /** Kiểm tra định dạng/magic bytes ảnh rồi đẩy lên Cloudinary theo thư mục target. */
    public MediaUploadResponse uploadImage(MultipartFile file, MediaTarget target) {
        if (!properties.enabled()) {
            throw new BadRequestException("CLOUDINARY_NOT_CONFIGURED",
                    "Cloudinary chưa được cấu hình (thiếu CLOUDINARY_CLOUD_NAME, CLOUDINARY_API_KEY hoặc CLOUDINARY_API_SECRET).");
        }
        byte[] bytes = validateAndReadBytes(file);
        String folder = properties.folderFor(target);
        long timestamp = Instant.now().getEpochSecond();

        Map<String, String> paramsToSign = new TreeMap<>();
        paramsToSign.put("folder", folder);
        paramsToSign.put("timestamp", String.valueOf(timestamp));
        String signature = sign(paramsToSign);

        String originalName = sanitizeFilename(file.getOriginalFilename());
        ByteArrayResource resource = new ByteArrayResource(bytes) {
            @Override
            public String getFilename() {
                return originalName;
            }
        };

        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", resource);
        body.add("api_key", properties.apiKey());
        body.add("timestamp", String.valueOf(timestamp));
        body.add("folder", folder);
        body.add("signature", signature);

        String endpoint = CLOUDINARY_API_BASE + "/" + properties.cloudName() + "/image/upload";
        try {
            String responseJson = restClient.post()
                    .uri(endpoint)
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(body)
                    .retrieve()
                    .body(String.class);
            JsonNode root = objectMapper.readTree(responseJson);
            String secureUrl = root.path("secure_url").asText("");
            String publicId = root.path("public_id").asText("");
            if (secureUrl.isBlank() || publicId.isBlank()) {
                throw new BadRequestException("CLOUDINARY_UPLOAD_FAILED",
                        "Cloudinary không trả về secure_url/public_id hợp lệ.");
            }
            return new MediaUploadResponse(
                    secureUrl,
                    publicId,
                    root.hasNonNull("width") ? root.get("width").asInt() : null,
                    root.hasNonNull("height") ? root.get("height").asInt() : null,
                    root.hasNonNull("format") ? root.get("format").asText() : null,
                    root.hasNonNull("bytes") ? root.get("bytes").asLong() : null
            );
        } catch (RestClientResponseException ex) {
            log.warn("Cloudinary upload lỗi HTTP {}: {}", ex.getStatusCode().value(), ex.getResponseBodyAsString());
            throw new BadRequestException("CLOUDINARY_UPLOAD_FAILED",
                    "Tải ảnh lên Cloudinary thất bại (HTTP " + ex.getStatusCode().value() + ").");
        } catch (BadRequestException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn("Cloudinary upload lỗi: {}", ex.getMessage());
            throw new BadRequestException("CLOUDINARY_UPLOAD_FAILED",
                    "Không thể tải ảnh lên Cloudinary: " + ex.getMessage());
        }
    }

    /**
     * Xoá ảnh cũ trên Cloudinary nếu bật cleanup và public_id thuộc đúng thư mục môi trường hiện tại.
     * Lỗi mạng/Cloudinary chỉ ghi cảnh báo để không làm hỏng giao dịch lưu/xoá sách.
     */
    public void destroyIfOwned(String publicId) {
        if (publicId == null || publicId.isBlank() || !properties.cleanupAllowed()) {
            return;
        }
        String trimmed = publicId.trim();
        String expectedPrefix = properties.uploadFolder() + "/";
        if (!trimmed.startsWith(expectedPrefix)) {
            log.debug("Bỏ qua xoá Cloudinary vì public_id '{}' không thuộc thư mục môi trường '{}'.",
                    trimmed, properties.uploadFolder());
            return;
        }

        long timestamp = Instant.now().getEpochSecond();
        Map<String, String> paramsToSign = new TreeMap<>();
        paramsToSign.put("public_id", trimmed);
        paramsToSign.put("timestamp", String.valueOf(timestamp));
        String signature = sign(paramsToSign);

        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("public_id", trimmed);
        body.add("api_key", properties.apiKey());
        body.add("timestamp", String.valueOf(timestamp));
        body.add("signature", signature);

        String endpoint = CLOUDINARY_API_BASE + "/" + properties.cloudName() + "/image/destroy";
        try {
            restClient.post()
                    .uri(endpoint)
                    .contentType(MediaType.MULTIPART_FORM_DATA)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
            log.debug("Đã xoá ảnh cũ trên Cloudinary: {}", trimmed);
        } catch (Exception ex) {
            log.warn("Không xoá được ảnh cũ trên Cloudinary ({}): {}", trimmed, ex.getMessage());
        }
    }

    private byte[] validateAndReadBytes(MultipartFile file) {
        if (file == null || file.isEmpty() || file.getSize() <= 0) {
            throw new BadRequestException("MEDIA_EMPTY_FILE", "Vui lòng chọn tệp ảnh để tải lên.");
        }
        if (file.getSize() > properties.maxImageBytes()) {
            long maxMb = Math.max(1, properties.maxImageBytes() / (1024 * 1024));
            throw new BadRequestException("MEDIA_FILE_TOO_LARGE",
                    "Ảnh vượt quá dung lượng tối đa " + maxMb + "MB.");
        }
        String contentType = file.getContentType();
        if (contentType != null && !contentType.isBlank()
                && !ALLOWED_CONTENT_TYPES.contains(contentType.toLowerCase())
                && !"application/octet-stream".equalsIgnoreCase(contentType)) {
            throw new BadRequestException("MEDIA_UNSUPPORTED_TYPE",
                    "Chỉ hỗ trợ ảnh JPG, PNG hoặc WebP.");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new BadRequestException("MEDIA_READ_ERROR", "Không đọc được dữ liệu ảnh tải lên.");
        }
        if (!hasImageMagic(bytes)) {
            throw new BadRequestException("MEDIA_UNSUPPORTED_TYPE",
                    "Nội dung tệp không phải ảnh JPG, PNG hoặc WebP hợp lệ.");
        }
        return bytes;
    }

    private static boolean hasImageMagic(byte[] b) {
        if (b == null || b.length < 12) {
            return false;
        }
        boolean jpeg = (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF;
        boolean png = (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G'
                && b[4] == 0x0D && b[5] == 0x0A && b[6] == 0x1A && b[7] == 0x0A;
        boolean webp = b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P';
        return jpeg || png || webp;
    }

    private String sign(Map<String, String> sortedParams) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> entry : sortedParams.entrySet()) {
            if (!sb.isEmpty()) {
                sb.append('&');
            }
            sb.append(entry.getKey()).append('=').append(entry.getValue());
        }
        sb.append(properties.apiSecret());
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] digest = md.digest(sb.toString().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("Thiếu thuật toán SHA-1 trong JVM.", ex);
        }
    }

    private static String sanitizeFilename(String original) {
        if (original == null || original.isBlank()) {
            return "cover.jpg";
        }
        String name = original.replace('\\', '/');
        int slash = name.lastIndexOf('/');
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        return name.isBlank() ? "cover.jpg" : name;
    }
}
