package com.bookstore.media;

/** Kết quả upload ảnh lên Cloudinary trả về cho Admin UI. */
public record MediaUploadResponse(
        String url,
        String publicId,
        Integer width,
        Integer height,
        String format,
        Long bytes
) {
}
