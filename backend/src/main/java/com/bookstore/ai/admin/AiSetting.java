package com.bookstore.ai.admin;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

/**
 * Một khoá cấu hình AI chạy runtime (bảng {@code ai_settings}, docs/08 §11).
 * Khác BaseEntity vì PK là {@code key} (varchar) chứ không phải UUID.
 */
@Entity
@Table(name = "ai_settings")
public class AiSetting {

    @Id
    @Column(length = 100)
    private String key;

    @Column(columnDefinition = "text")
    private String value;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

    public String getKey() {
        return key;
    }

    public void setKey(String key) {
        this.key = key;
    }

    public String getValue() {
        return value;
    }

    public void setValue(String value) {
        this.value = value;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }
}