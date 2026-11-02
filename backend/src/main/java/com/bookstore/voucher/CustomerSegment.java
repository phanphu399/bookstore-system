package com.bookstore.voucher;

import com.bookstore.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

/**
 * Phân khúc khách hàng (V46) — dùng để nhắm mã giảm giá cho nhóm khách.
 *
 * <p>{@code buildMode = auto} dành cho phân khúc sinh từ lịch sử mua; {@code manual}
 * là khách được admin gán tay. Hiện tại mã nguồn chỉ hỗ trợ gán tay, phần {@code auto}
 * giữ sẵn để không phải đổi schema sau này.
 */
@Entity
@Table(name = "customer_segments")
public class CustomerSegment extends BaseEntity {

    @Column(nullable = false, unique = true, length = 100)
    private String name;

    @Column(length = 500)
    private String description;

    @Column(length = 20)
    private String color;

    @Column(name = "build_mode", nullable = false, length = 20)
    private String buildMode = "manual";

    protected CustomerSegment() {
    }

    public CustomerSegment(String name, String description, String color, String buildMode) {
        this.name = name;
        this.description = description;
        this.color = color;
        this.buildMode = buildMode == null || buildMode.isBlank() ? "manual" : buildMode;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getColor() {
        return color;
    }

    public void setColor(String color) {
        this.color = color;
    }

    public String getBuildMode() {
        return buildMode;
    }

    public void setBuildMode(String buildMode) {
        this.buildMode = buildMode;
    }
}