package com.bookstore.banner.dto;

import com.bookstore.banner.Banner;

import java.time.Instant;
import java.util.UUID;

public record BannerResponse(
        UUID id,
        String position,
        String eyebrow,
        String title,
        String description,
        String ctaLabel,
        String ctaHref,
        String tone,
        String layout,
        String imageUrl,
        String videoUrl,
        boolean isVideoMuted,
        int sortOrder,
        boolean active,
        Instant startsAt,
        Instant endsAt,
        long viewCount,
        long clickCount
) {

    public static BannerResponse from(Banner banner) {
        return new BannerResponse(
                banner.getId(),
                banner.getPosition(),
                banner.getEyebrow(),
                banner.getTitle(),
                banner.getDescription(),
                banner.getCtaLabel(),
                banner.getCtaHref(),
                banner.getTone(),
                banner.getLayout(),
                banner.getImageUrl(),
                banner.getVideoUrl(),
                banner.isVideoMuted(),
                banner.getSortOrder(),
                banner.isActive(),
                banner.getStartsAt(),
                banner.getEndsAt(),
                banner.getViewCount(),
                banner.getClickCount());
    }
}
