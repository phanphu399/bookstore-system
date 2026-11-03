package com.bookstore.review;

import com.bookstore.audit.AuditService;
import com.bookstore.book.Book;
import com.bookstore.book.BookLevel;
import com.bookstore.book.BookRepository;
import com.bookstore.common.dto.PageResponse;
import com.bookstore.common.exception.NotFoundException;
import com.bookstore.order.OrderRepository;
import com.bookstore.review.dto.ReviewHelpfulResponse;
import com.bookstore.review.dto.ReviewResponse;
import com.bookstore.review.dto.ReviewSummaryResponse;
import com.bookstore.user.User;
import com.bookstore.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReviewServiceTest {

    @Mock
    private ReviewRepository reviewRepository;

    @Mock
    private ReviewVoteRepository voteRepository;

    @Mock
    private BookRepository bookRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private AuditService auditService;

    private ReviewService service;

    @BeforeEach
    void setUp() {
        service = new ReviewService(reviewRepository, voteRepository,
                bookRepository, userRepository, orderRepository, auditService);
    }

    private Review review(UUID id, UUID bookId, String bookTitle, UUID userId, int rating) {
        Book book = new Book();
        book.setId(bookId);
        book.setTitle(bookTitle);
        book.setSlug("slug-" + bookId);
        book.setImageUrl("https://img.test/" + bookId + ".jpg");
        book.setPrice(new BigDecimal("120000"));
        book.setLevel(BookLevel.BEGINNER);
        book.setActive(true);

        User user = new User();
        user.setId(userId);
        user.setFullName("Nguyen Van A");

        Review review = new Review();
        review.setId(id);
        review.setBook(book);
        review.setUser(user);
        review.setRating(rating);
        review.setStatus(ReviewStatus.APPROVED);
        return review;
    }

    private ReviewVoteRepository.VoteCount count(UUID reviewId, long count) {
        return new ReviewVoteRepository.VoteCount() {
            @Override
            public UUID getReviewId() {
                return reviewId;
            }

            @Override
            public long getCount() {
                return count;
            }
        };
    }

    private ReviewRepository.RatingHistogramRow row(int rating, long count) {
        return new ReviewRepository.RatingHistogramRow() {
            @Override
            public int getRating() {
                return rating;
            }

            @Override
            public long getCount() {
                return count;
            }
        };
    }

    @Test
    @DisplayName("approvedByBook lọc theo số sao và thêm số phiếu hữu ích")
    void approvedByBook_filtersByRatingAndEnrichesHelpful() {
        UUID bookId = UUID.randomUUID();
        UUID reviewId = UUID.randomUUID();
        Review review = review(reviewId, bookId, "Django cho nguoi moi", UUID.randomUUID(), 5);

        when(reviewRepository.findApprovedByBookAndRating(
                org.mockito.ArgumentMatchers.eq(bookId),
                org.mockito.ArgumentMatchers.eq(ReviewStatus.APPROVED),
                org.mockito.ArgumentMatchers.eq(5),
                org.mockito.ArgumentMatchers.any()))
                .thenReturn(new PageImpl<>(List.of(review)));
        when(voteRepository.countByReviewIdIn(anyList())).thenReturn(List.of(count(reviewId, 7)));

        ReviewResponse response = service.approvedByBook(bookId, 1, 20, 5)
                .items().stream().findFirst().orElseThrow();

        assertThat(response.rating()).isEqualTo(5);
        assertThat(response.helpfulCount()).isEqualTo(7);
        assertThat(response.helpful()).isFalse();
    }

    @Test
    @DisplayName("approvedByBook bỏ qua rating ngoài khoảng 1–5 (trả về danh sách đầy đủ)")
    void approvedByBook_ignoresInvalidRating() {
        UUID bookId = UUID.randomUUID();
        when(reviewRepository.findApprovedByBook(
                org.mockito.ArgumentMatchers.eq(bookId),
                org.mockito.ArgumentMatchers.eq(ReviewStatus.APPROVED),
                org.mockito.ArgumentMatchers.any()))
                .thenReturn(new PageImpl<>(List.of()));

        PageResponse<ReviewResponse> result = service.approvedByBook(bookId, 1, 20, 6);

        assertThat(result.items()).isEmpty();
        verify(reviewRepository, never()).findApprovedByBookAndRating(any(), any(), anyInt(), any());
    }

    @Test
    @DisplayName("summary tính điểm trung bình + histogram đủ 5 mức sao")
    void summary_computesAvgAndFullHistogram() {
        UUID bookId = UUID.randomUUID();
        when(reviewRepository.findHistogram(bookId, ReviewStatus.APPROVED))
                .thenReturn(List.of(row(5, 2), row(4, 1), row(3, 1)));

        ReviewSummaryResponse result = service.summary(bookId);

        assertThat(result.ratingCount()).isEqualTo(4);
        assertThat(result.avgRating()).isEqualTo(4.3);
        assertThat(result.distribution()).containsEntry(1, 0L).containsEntry(5, 2L);
    }

    @Test
    @DisplayName("toggleHelpful thêm phiếu khi chưa có")
    void toggleHelpful_addsVoteWhenAbsent() {
        UUID reviewId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        Review review = review(reviewId, UUID.randomUUID(), "Sach", userId, 5);
        when(reviewRepository.findActiveById(reviewId)).thenReturn(Optional.of(review));
        when(voteRepository.findByIdReviewIdAndIdUserId(reviewId, userId)).thenReturn(Optional.empty());
        when(voteRepository.countByReviewIdIn(anyList())).thenReturn(List.of(count(reviewId, 3)));

        ReviewHelpfulResponse result = service.toggleHelpful(userId, reviewId);

        assertThat(result.helpful()).isTrue();
        assertThat(result.helpfulCount()).isEqualTo(3);
        verify(voteRepository).save(any(ReviewVote.class));
    }

    @Test
    @DisplayName("toggleHelpful huỷ phiếu khi đã bình chọn")
    void toggleHelpful_removesVoteWhenPresent() {
        UUID reviewId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        Review review = review(reviewId, UUID.randomUUID(), "Sach", userId, 4);
        ReviewVote vote = new ReviewVote(reviewId, userId);

        when(reviewRepository.findActiveById(reviewId)).thenReturn(Optional.of(review));
        when(voteRepository.findByIdReviewIdAndIdUserId(reviewId, userId)).thenReturn(Optional.of(vote));
        when(voteRepository.countByReviewIdIn(anyList())).thenReturn(List.of());

        ReviewHelpfulResponse result = service.toggleHelpful(userId, reviewId);

        assertThat(result.helpful()).isFalse();
        assertThat(result.helpfulCount()).isZero();
        verify(voteRepository).delete(vote);
        verify(voteRepository, never()).save(any(ReviewVote.class));
    }

    @Test
    @DisplayName("toggleHelpful từ chối đánh giá không tồn tại")
    void toggleHelpful_throwsWhenReviewMissing() {
        UUID reviewId = UUID.randomUUID();
        when(reviewRepository.findActiveById(reviewId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.toggleHelpful(UUID.randomUUID(), reviewId))
                .isInstanceOf(NotFoundException.class);
        verify(voteRepository, never()).save(any(ReviewVote.class));
    }
}