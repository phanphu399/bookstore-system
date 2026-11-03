package com.bookstore.review;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.CreationTimestamp;

import java.io.Serializable;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Bình chọn "Hữu ích" cho đánh giá (docs/03 UC-REV-01): mỗi user 1 phiếu/đánh giá,
 * Xoá mềm không áp dụng (phiếu chỉ là dữ liệu phụ trợ, cascade theo review/user).
 */
@Entity
@Table(name = "review_votes")
public class ReviewVote {

    @Embeddable
    public static class ReviewVoteId implements Serializable {
        @Column(name = "review_id")
        private UUID reviewId;

        @Column(name = "user_id")
        private UUID userId;

        protected ReviewVoteId() {
        }

        public ReviewVoteId(UUID reviewId, UUID userId) {
            this.reviewId = reviewId;
            this.userId = userId;
        }

        public UUID getReviewId() {
            return reviewId;
        }

        public UUID getUserId() {
            return userId;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof ReviewVoteId that)) {
                return false;
            }
            return Objects.equals(reviewId, that.reviewId) && Objects.equals(userId, that.userId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(reviewId, userId);
        }
    }

    @EmbeddedId
    private ReviewVoteId id;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    protected ReviewVote() {
    }

    public ReviewVote(UUID reviewId, UUID userId) {
        this.id = new ReviewVoteId(reviewId, userId);
    }

    public ReviewVoteId getId() {
        return id;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}