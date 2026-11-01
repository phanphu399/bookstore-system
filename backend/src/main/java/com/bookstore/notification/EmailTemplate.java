package com.bookstore.notification;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Bản ghi đè nội dung đoạn văn do admin sửa trên web (docs/17 §3).
 * Bảng rỗng = dùng câu chữ mặc định trong {@link EmailTemplateKey#blocks()};
 * xoá bản ghi để trở về mặc định.
 */
@Entity
@Table(name = "email_templates")
public class EmailTemplate {

    @Id
    @Column(name = "template_key", nullable = false, length = 64)
    private String key;

    @Column(nullable = false, length = 255)
    private String subject;

    /** Map {@code <blockKey> -> nội dung đoạn văn}; chỉ chứa đoạn admin đã sửa. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private Map<String, String> blocks = new LinkedHashMap<>();

    @Column(name = "updated_by")
    private UUID updatedBy;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private Instant updatedAt;

    public String getKey() {
        return key;
    }

    public void setKey(String key) {
        this.key = key;
    }

    public String getSubject() {
        return subject;
    }

    public void setSubject(String subject) {
        this.subject = subject;
    }

    public Map<String, String> getBlocks() {
        return blocks;
    }

    public void setBlocks(Map<String, String> blocks) {
        this.blocks = blocks == null ? new LinkedHashMap<>() : new LinkedHashMap<>(blocks);
    }

    public UUID getUpdatedBy() {
        return updatedBy;
    }

    public void setUpdatedBy(UUID updatedBy) {
        this.updatedBy = updatedBy;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
