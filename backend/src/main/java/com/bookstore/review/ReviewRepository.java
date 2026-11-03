package com.bookstore.review;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

public interface ReviewRepository extends JpaRepository<Review, UUID> {

    @Query("select r from Review r left join fetch r.user left join fetch r.book "
            + "where r.book.id = :bookId and r.status = :status "
            + "and r.deleted = false order by r.createdAt desc")
    Page<Review> findApprovedByBook(@Param("bookId") UUID bookId,
                                    @Param("status") ReviewStatus status,
                                    Pageable pageable);

    @Query("select r from Review r left join fetch r.user left join fetch r.book "
            + "where r.book.id = :bookId and r.status = :status and r.rating = :rating "
            + "and r.deleted = false order by r.createdAt desc")
    Page<Review> findApprovedByBookAndRating(@Param("bookId") UUID bookId,
                                             @Param("status") ReviewStatus status,
                                             @Param("rating") int rating,
                                             Pageable pageable);

    interface RatingHistogramRow {
        int getRating();

        long getCount();
    }

    @Query("select r.rating as rating, count(r) as count from Review r "
            + "where r.book.id = :bookId and r.status = :status and r.deleted = false "
            + "group by r.rating")
    java.util.List<RatingHistogramRow> findHistogram(@Param("bookId") UUID bookId,
                                                     @Param("status") ReviewStatus status);

    interface RatingAggregate {
        UUID getBookId();

        java.math.BigDecimal getAvgRating();

        long getRatingCount();
    }

    @Query("select r.book.id as bookId, avg(r.rating) as avgRating, count(r) as ratingCount "
            + "from Review r where r.book.id in :bookIds "
            + "and r.status = :status and r.deleted = false "
            + "group by r.book.id")
    java.util.List<RatingAggregate> findApprovedStats(@Param("bookIds") Collection<UUID> bookIds,
                                                      @Param("status") ReviewStatus status);

    interface RatingStats {
        java.math.BigDecimal getAvgRating();

        long getRatingCount();
    }

    @Query("select coalesce(avg(r.rating), 0) as avgRating, count(r) as ratingCount from Review r "
            + "where r.book.id = :bookId "
            + "and r.status = :status and r.deleted = false")
    RatingStats findApprovedStatsForBook(@Param("bookId") UUID bookId,
                                         @Param("status") ReviewStatus status);

    Optional<Review> findFirstByUserIdAndBookId(UUID userId, UUID bookId);

    @Query("select r from Review r left join fetch r.user left join fetch r.book "
            + "where r.user.id = :userId and r.book.id = :bookId and r.deleted = false")
    Optional<Review> findFirstByUserIdAndBookIdAndDeletedFalse(@Param("userId") UUID userId, @Param("bookId") UUID bookId);

    @Query("select r from Review r left join fetch r.user left join fetch r.book "
            + "where r.id = :id and r.deleted = false")
    Optional<Review> findActiveById(@Param("id") UUID id);

    @Query("select r from Review r left join fetch r.user left join fetch r.book "
            + "where r.status = :status and r.deleted = false order by r.createdAt desc")
    Page<Review> findLatestApproved(@Param("status") ReviewStatus status, Pageable pageable);
}