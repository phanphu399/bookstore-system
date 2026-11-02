package com.bookstore.voucher;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

/** Khách thuộc một phân khúc (V46) — admin gán tay từ trang quản trị. */
@Entity
@Table(name = "customer_segment_members")
public class CustomerSegmentMember {

    @EmbeddedId
    private Key id;

    @Column(name = "added_at", nullable = false)
    private Instant addedAt;

    protected CustomerSegmentMember() {
    }

    public CustomerSegmentMember(Key key) {
        this.id = key;
        this.addedAt = Instant.now();
    }

    public Key getId() {
        return id;
    }

    public Instant getAddedAt() {
        return addedAt;
    }

    /** Khoá ghép (segment_id, user_id) — PK gốm 2 cột nên phải nhúng. */
    @Embeddable
    public record Key(UUID segmentId, UUID userId) implements Serializable {
    }
}