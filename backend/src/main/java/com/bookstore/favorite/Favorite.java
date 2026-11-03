package com.bookstore.favorite;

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

@Entity
@Table(name = "favorites")
public class Favorite {

    @EmbeddedId
    private FavoriteId id;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private Instant createdAt;

    protected Favorite() {
    }

    public Favorite(UUID userId, UUID bookId) {
        this.id = new FavoriteId(userId, bookId);
    }

    public FavoriteId getId() {
        return id;
    }

    public void setId(FavoriteId id) {
        this.id = id;
    }

    public UUID getUserId() {
        return id == null ? null : id.getUserId();
    }

    public UUID getBookId() {
        return id == null ? null : id.getBookId();
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    @Embeddable
    public static class FavoriteId implements Serializable {

        @Column(name = "user_id")
        private UUID userId;

        @Column(name = "book_id")
        private UUID bookId;

        protected FavoriteId() {
        }

        public FavoriteId(UUID userId, UUID bookId) {
            this.userId = userId;
            this.bookId = bookId;
        }

        public UUID getUserId() {
            return userId;
        }

        public void setUserId(UUID userId) {
            this.userId = userId;
        }

        public UUID getBookId() {
            return bookId;
        }

        public void setBookId(UUID bookId) {
            this.bookId = bookId;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof FavoriteId that)) {
                return false;
            }
            return Objects.equals(userId, that.userId) && Objects.equals(bookId, that.bookId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(userId, bookId);
        }
    }
}