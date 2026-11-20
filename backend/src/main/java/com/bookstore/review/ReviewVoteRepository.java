package com.bookstore.review;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReviewVoteRepository extends JpaRepository<ReviewVote, ReviewVote.ReviewVoteId> {

    interface VoteCount {
        UUID getReviewId();

        long getCount();
    }

    @Query("select v.id.reviewId as reviewId, count(v) as count from ReviewVote v "
            + "where v.id.reviewId in :reviewIds group by v.id.reviewId")
    List<VoteCount> countByReviewIdIn(@Param("reviewIds") Collection<UUID> reviewIds);

    @Query("select v.id.reviewId from ReviewVote v "
            + "where v.id.reviewId in :reviewIds and v.id.userId = :userId")
    List<UUID> reviewIdsVotedBy(@Param("reviewIds") Collection<UUID> reviewIds,
                                @Param("userId") UUID userId);

    Optional<ReviewVote> findByIdReviewIdAndIdUserId(UUID reviewId, UUID userId);
}