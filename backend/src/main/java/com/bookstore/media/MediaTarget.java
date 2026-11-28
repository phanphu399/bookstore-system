package com.bookstore.media;

import com.bookstore.common.exception.BadRequestException;

import java.util.Locale;

/** Phân loại thư mục upload ảnh trên Cloudinary để tái sử dụng cho sách/banner sau này. */
public enum MediaTarget {
    BOOKS("books"),
    BANNERS("banners");

    private final String folderSegment;

    MediaTarget(String folderSegment) {
        this.folderSegment = folderSegment;
    }

    public String folderSegment() {
        return folderSegment;
    }

    public static MediaTarget fromParam(String raw) {
        if (raw == null || raw.isBlank()) {
            return BOOKS;
        }
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "books", "book" -> BOOKS;
            case "banners", "banner" -> BANNERS;
            default -> throw new BadRequestException("MEDIA_INVALID_TARGET",
                    "Target upload không hợp lệ (chỉ hỗ trợ books hoặc banners).");
        };
    }
}
