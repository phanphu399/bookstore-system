package com.bookstore.banner.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/**
 * Payload tạo/sửa banner (admin): chữ + màu (tone preset) + link + ảnh URL —
 * không upload file, ảnh chỉ bằng URL ngoài/CDN.
 */
public record BannerUpsertRequest(
        @Size(max = 200, message = "Tiêu đề banner tối đa 200 ký tự")
        String title,

        @Size(max = 120, message = "Eyebrow tối đa 120 ký tự")
        String eyebrow,

        @Size(max = 500, message = "Mô tả tối đa 500 ký tự")
        String description,

        @Size(max = 80, message = "Nhãn nút tối đa 80 ký tự")
        String ctaLabel,

        @Size(max = 500, message = "Link nút tối đa 500 ký tự")
        String ctaHref,

        @NotBlank(message = "Vị trí banner không được để trống")
        @Size(max = 16)
        String position,

        @Size(max = 32)
        String tone,

        @Size(max = 16)
        String layout,

        @Size(max = 1000, message = "Ảnh URL tối đa 1000 ký tự")
        String imageUrl,

        @Size(max = 1000, message = "Video URL tối đa 1000 ký tự")
        String videoUrl,

        Boolean isVideoMuted,

        Integer sortOrder,

        Boolean active,

        Instant startsAt,

        Instant endsAt
) {
}
