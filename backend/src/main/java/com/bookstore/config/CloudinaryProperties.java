package com.bookstore.config;

import com.bookstore.media.MediaTarget;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Cấu hình Cloudinary cho upload ảnh (đọc từ biến môi trường, không hard-code secret).
 */
@ConfigurationProperties(prefix = "app.cloudinary")
public record CloudinaryProperties(
        String cloudName,
        String apiKey,
        String apiSecret,
        String uploadFolder,
        Boolean cleanupEnabled,
        Long maxImageBytes
) {
    private static final String DEFAULT_FOLDER = "novera/dev/books";
    private static final long DEFAULT_MAX_IMAGE_BYTES = 5L * 1024 * 1024;

    public CloudinaryProperties {
        cloudName = trim(cloudName);
        apiKey = trim(apiKey);
        apiSecret = trim(apiSecret);
        uploadFolder = trim(uploadFolder);
        if (uploadFolder.isEmpty()) {
            uploadFolder = DEFAULT_FOLDER;
        }
        while (uploadFolder.endsWith("/")) {
            uploadFolder = uploadFolder.substring(0, uploadFolder.length() - 1);
        }
        if (cleanupEnabled == null) {
            cleanupEnabled = false;
        }
        if (maxImageBytes == null || maxImageBytes <= 0) {
            maxImageBytes = DEFAULT_MAX_IMAGE_BYTES;
        }
    }

    public boolean enabled() {
        return !cloudName.isEmpty() && !apiKey.isEmpty() && !apiSecret.isEmpty();
    }

    public boolean cleanupAllowed() {
        return enabled() && Boolean.TRUE.equals(cleanupEnabled);
    }

    /** Thư mục upload theo đối tượng; books dùng đúng uploadFolder cấu hình, target khác tách nhánh anh em. */
    public String folderFor(MediaTarget target) {
        if (target == null || target == MediaTarget.BOOKS) {
            return uploadFolder;
        }
        if (uploadFolder.endsWith("/books")) {
            return uploadFolder.substring(0, uploadFolder.length() - "books".length()) + target.folderSegment();
        }
        return uploadFolder + "/" + target.folderSegment();
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }
}
