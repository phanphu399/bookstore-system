package com.bookstore.banner;

import com.bookstore.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * Banner trang chủ quản lý bằng nội dung (V61): admin sửa chữ/màu/link/ảnh URL,
 * khách xem public. position HERO (carousel) / SIDE (cột phải) / WIDE (dải ngang);
 * layout SPLIT/CENTER/IMAGE; tone màu nền phẳng preset.
 */
@Entity
@Table(name = "banners")
public class Banner extends BaseEntity {

    @Column(nullable = false, length = 16)
    private String position;

    @Column(length = 120)
    private String eyebrow;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(length = 500)
    private String description;

    @Column(name = "cta_label", length = 80)
    private String ctaLabel;

    @Column(name = "cta_href", length = 500)
    private String ctaHref;

    @Column(nullable = false, length = 32)
    private String tone;

    @Column(nullable = false, length = 16)
    private String layout;

    @Column(name = "image_url", length = 1000)
    private String imageUrl;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "starts_at")
    private Instant startsAt;

    @Column(name = "ends_at")
    private Instant endsAt;

    @Column(name = "video_url", length = 1000)
    private String videoUrl;

    @Column(name = "is_video_muted", nullable = false)
    private boolean isVideoMuted = true;

    /** Tổng lượt hiển thị (V78) — tăng qua public POST /api/banners/{id}/view. */
    @Column(name = "view_count", nullable = false)
    private long viewCount;

    /** Tổng lượt bấm CTA (V78) — tăng qua public POST /api/banners/{id}/click. */
    @Column(name = "click_count", nullable = false)
    private long clickCount;

    public String getPosition() {
        return position;
    }

    public void setPosition(String position) {
        this.position = position;
    }

    public String getEyebrow() {
        return eyebrow;
    }

    public void setEyebrow(String eyebrow) {
        this.eyebrow = eyebrow;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getCtaLabel() {
        return ctaLabel;
    }

    public void setCtaLabel(String ctaLabel) {
        this.ctaLabel = ctaLabel;
    }

    public String getCtaHref() {
        return ctaHref;
    }

    public void setCtaHref(String ctaHref) {
        this.ctaHref = ctaHref;
    }

    public String getTone() {
        return tone;
    }

    public void setTone(String tone) {
        this.tone = tone;
    }

    public String getLayout() {
        return layout;
    }

    public void setLayout(String layout) {
        this.layout = layout;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public void setImageUrl(String imageUrl) {
        this.imageUrl = imageUrl;
    }

    public String getVideoUrl() {
        return videoUrl;
    }

    public void setVideoUrl(String videoUrl) {
        this.videoUrl = videoUrl;
    }

    public boolean isVideoMuted() {
        return isVideoMuted;
    }

    public void setVideoMuted(boolean videoMuted) {
        this.isVideoMuted = videoMuted;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public void setStartsAt(Instant startsAt) {
        this.startsAt = startsAt;
    }

    public Instant getEndsAt() {
        return endsAt;
    }

    public void setEndsAt(Instant endsAt) {
        this.endsAt = endsAt;
    }

    public long getViewCount() {
        return viewCount;
    }

    public void setViewCount(long viewCount) {
        this.viewCount = viewCount;
    }

    public long getClickCount() {
        return clickCount;
    }

    public void setClickCount(long clickCount) {
        this.clickCount = clickCount;
    }
}
