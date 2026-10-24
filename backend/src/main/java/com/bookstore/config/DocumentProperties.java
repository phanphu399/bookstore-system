package com.bookstore.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Cấu hình lưu trữ tài liệu PDF (docs/09-rag-design.md §2.2) — từ env, không hard-code.
 *
 * <p>Hai nguồn lưu trữ: {@code storageProvider=fs} (đĩa local, mặc định khi phát triển) và
 * {@code storageProvider=supabase} (Supabase Storage — bắt buộc khi deploy lên nền tảng có
 * đĩa ephemeral như Render, vì mỗi lần deploy/restart đĩa local bị xoá sạch và tài liệu
 * không còn index lại được). Ở chế độ supabase, đĩa local chỉ còn là cache đọc nhanh.
 */
@ConfigurationProperties(prefix = "app.document")
public record DocumentProperties(
        String storageRoot,
        Long maxFileSizeBytes,
        Integer minMeaningfulChars,
        String storageProvider,
        String supabaseUrl,
        String supabaseServiceRoleKey,
        String supabaseBucket
) {
    public static final String PROVIDER_FS = "fs";
    public static final String PROVIDER_SUPABASE = "supabase";

    public DocumentProperties {
        if (storageRoot == null || storageRoot.isBlank()) {
            storageRoot = "./data/documents";
        }
        if (maxFileSizeBytes == null || maxFileSizeBytes <= 0) {
            maxFileSizeBytes = 20L * 1024 * 1024;
        }
        if (minMeaningfulChars == null || minMeaningfulChars < 0) {
            minMeaningfulChars = 40;
        }
        if (supabaseUrl == null) {
            supabaseUrl = "";
        }
        if (supabaseServiceRoleKey == null) {
            supabaseServiceRoleKey = "";
        }
        if (supabaseBucket == null || supabaseBucket.isBlank()) {
            supabaseBucket = "documents";
        }
        supabaseUrl = supabaseUrl.trim();
        supabaseServiceRoleKey = supabaseServiceRoleKey.trim();
        // provider mặc định = supabase nếu đã có đủ URL + service role key, ngược lại = fs.
        if (storageProvider == null || storageProvider.isBlank()) {
            storageProvider = supabaseEnabled(supabaseUrl, supabaseServiceRoleKey)
                    ? PROVIDER_SUPABASE : PROVIDER_FS;
        } else {
            storageProvider = storageProvider.trim().toLowerCase();
        }
    }

    /** Đã cấu hình đủ để dùng Supabase Storage làm nguồn bền vững cho PDF. */
    public boolean supabaseEnabled() {
        return PROVIDER_SUPABASE.equals(storageProvider) && supabaseEnabled(supabaseUrl, supabaseServiceRoleKey);
    }

    private static boolean supabaseEnabled(String url, String key) {
        return url != null && !url.isBlank() && key != null && !key.isBlank();
    }
}
