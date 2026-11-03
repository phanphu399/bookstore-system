package com.bookstore.review;

import com.bookstore.audit.AuditActions;
import com.bookstore.audit.AuditService;
import com.bookstore.book.Book;
import com.bookstore.book.BookRepository;
import com.bookstore.common.dto.PageResponse;
import com.bookstore.common.exception.ConflictException;
import com.bookstore.common.exception.ForbiddenActionException;
import com.bookstore.common.exception.NotFoundException;
import com.bookstore.order.OrderRepository;
import com.bookstore.order.OrderStatus;
import com.bookstore.common.security.AuthenticatedUser;
import com.bookstore.common.security.CurrentUser;
import com.bookstore.review.dto.ReviewEligibilityResponse;
import com.bookstore.review.dto.ReviewHelpfulResponse;
import com.bookstore.review.dto.ReviewRequest;
import com.bookstore.review.dto.ReviewResponse;
import com.bookstore.review.dto.ReviewSummaryResponse;
import com.bookstore.user.User;
import com.bookstore.user.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Đánh giá (docs/03 UC-REV-01, docs/07 §4.4).
 * Khách phải đã đặt mua sách (có đơn chứa sách, không phải CANCELLED) mới viết
 * được đánh giá; đánh giá được công khai ngay (không qua cổng duyệt).
 */
@Service
public class ReviewService {

    private final ReviewRepository reviewRepository;
    private final ReviewVoteRepository voteRepository;
    private final BookRepository bookRepository;
    private final UserRepository userRepository;
    private final OrderRepository orderRepository;
    /** Nhật ký thao tác đánh giá (V54) — chỉ ghi sau khi thao tác đã thành công. */
    private final AuditService auditService;

    public ReviewService(ReviewRepository reviewRepository,
                         ReviewVoteRepository voteRepository,
                         BookRepository bookRepository,
                         UserRepository userRepository,
                         OrderRepository orderRepository,
                         AuditService auditService) {
        this.reviewRepository = reviewRepository;
        this.voteRepository = voteRepository;
        this.bookRepository = bookRepository;
        this.userRepository = userRepository;
        this.orderRepository = orderRepository;
        this.auditService = auditService;
    }

    @Transactional
    public ReviewResponse create(UUID userId, UUID bookId, ReviewRequest request) {
        Book book = bookRepository.findActiveById(bookId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy sách."));
        boolean isAdmin = CurrentUser.isAdmin();
        if (!isAdmin && !orderRepository.userOrderedBook(userId, bookId, OrderStatus.CANCELLED)) {
            throw new ForbiddenActionException("Bạn cần đặt mua sách này trước khi đánh giá.");
        }
        if (reviewRepository.findFirstByUserIdAndBookIdAndDeletedFalse(userId, bookId).isPresent()) {
            throw new ConflictException("Bạn đã đánh giá sách này rồi.");
        }
        User user = userRepository.findActiveById(userId)
                .orElseThrow(() -> new NotFoundException("Người dùng không tồn tại."));

        Review review = new Review();
        review.setUser(user);
        review.setBook(book);
        review.setRating(request.rating());
        review.setTitle(request.title());
        review.setContent(request.content());
        // Không còn cổng duyệt: đánh giá công khai ngay khi gửi thành công.
        review.setStatus(ReviewStatus.APPROVED);
        ReviewResponse created = ReviewResponse.from(reviewRepository.save(review));
        // Sách đã được nạp đầy đủ ở trên nên lấy title không tốn truy vấn thêm.
        auditService.record(AuditActions.REVIEW_CREATED, AuditActions.RESOURCE_REVIEW,
                "Viết đánh giá " + review.getRating() + " sao cho sách: " + book.getTitle(),
                "reviewId=" + created.id() + ", bookId=" + bookId);
        return created;
    }

    @Transactional(readOnly = true)
    public ReviewEligibilityResponse checkEligibility(UUID bookId) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof AuthenticatedUser aUser)) {
            return new ReviewEligibilityResponse(
                    false, false, false, false,
                    "Vui lòng đăng nhập để viết đánh giá.", null);
        }

        UUID userId = aUser.id();
        boolean isAdmin = auth.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));

        Optional<Review> existing = reviewRepository.findFirstByUserIdAndBookIdAndDeletedFalse(userId, bookId);
        if (existing.isPresent()) {
            return new ReviewEligibilityResponse(
                    false, true, true, isAdmin,
                    "Bạn đã gửi đánh giá cho cuốn sách này.",
                    ReviewResponse.from(existing.get()));
        }

        boolean hasPurchased = isAdmin || orderRepository.userOrderedBook(userId, bookId, OrderStatus.CANCELLED);
        if (!hasPurchased) {
            return new ReviewEligibilityResponse(
                    false, false, false, isAdmin,
                    "Bạn cần đặt mua cuốn sách này trước khi có thể viết đánh giá.", null);
        }

        return new ReviewEligibilityResponse(
                true, true, false, isAdmin,
                isAdmin ? "Quyền Quản trị viên: Có thể viết đánh giá và xuất bản trực tiếp."
                        : "Đã xác thực đơn hàng thành công.", null);
    }

    @Transactional(readOnly = true)
    public PageResponse<ReviewResponse> approvedByBook(UUID bookId, int page, int size, Integer rating) {
        PageRequest pageable = PageRequest.of(Math.max(page - 1, 0), Math.min(size, 100));
        Page<Review> result = rating == null || rating < 1 || rating > 5
                ? reviewRepository.findApprovedByBook(bookId, ReviewStatus.APPROVED, pageable)
                : reviewRepository.findApprovedByBookAndRating(bookId, ReviewStatus.APPROVED, rating, pageable);
        return PageResponse.from(result, review -> enrich(review, currentUserId().orElse(null)));
    }

    @Transactional(readOnly = true)
    public ReviewSummaryResponse summary(UUID bookId) {
        List<ReviewRepository.RatingHistogramRow> rows = reviewRepository.findHistogram(bookId, ReviewStatus.APPROVED);
        Map<Integer, Long> distribution = new LinkedHashMap<>();
        long total = 0;
        double sum = 0;
        for (int star = 1; star <= 5; star++) {
            distribution.put(star, 0L);
        }
        for (ReviewRepository.RatingHistogramRow row : rows) {
            distribution.put(row.getRating(), row.getCount());
            total += row.getCount();
            sum += row.getRating() * row.getCount();
        }
        double avg = total == 0 ? 0.0 : sum / total;
        return new ReviewSummaryResponse(Math.round(avg * 10.0) / 10.0, total, distribution);
    }

    @Transactional
    public ReviewHelpfulResponse toggleHelpful(UUID userId, UUID reviewId) {
        Review review = findActive(reviewId);
        Optional<ReviewVote> existing = voteRepository.findByIdReviewIdAndIdUserId(reviewId, userId);
        if (existing.isPresent()) {
            voteRepository.delete(existing.get());
        } else {
            voteRepository.save(new ReviewVote(reviewId, userId));
        }
        long helpfulCount = voteRepository.countByReviewIdIn(List.of(reviewId)).stream()
                .mapToLong(ReviewVoteRepository.VoteCount::getCount).sum();
        return new ReviewHelpfulResponse(review.getId(), helpfulCount, existing.isEmpty());
    }

    @Transactional(readOnly = true)
    public List<ReviewResponse> latestApproved(int limit) {
        return reviewRepository.findLatestApproved(ReviewStatus.APPROVED, PageRequest.of(0, limit))
                .stream().map(ReviewResponse::from).toList();
    }

    // ------------------------------------------------------ Admin

    @Transactional
    public void delete(UUID reviewId, UUID callerId, boolean isAdmin) {
        Review review = findActive(reviewId);
        if (!isAdmin && !review.getUser().getId().equals(callerId)) {
            throw new ForbiddenActionException("Bạn không có quyền xoá đánh giá này.");
        }
        // review.getBook() là lazy proxy: chỉ lấy getId() (không khởi tạo) để không
        // phát sinh truy vấn chỉ phục vụ việc ghi nhật ký.
        UUID bookId = review.getBook().getId();
        reviewRepository.delete(review);
        auditService.record(AuditActions.REVIEW_DELETED, AuditActions.RESOURCE_REVIEW,
                "Xoá đánh giá #" + reviewId + " (sách " + bookId + ")",
                "reviewId=" + reviewId);
    }

    private Review findActive(UUID id) {
        return reviewRepository.findActiveById(id)
                .orElseThrow(() -> new NotFoundException("Đánh giá không tồn tại."));
    }

    /** Review + số phiếu "Hữu ích" + cờ người dùng hiện tại đã vote chưa. */
    private ReviewResponse enrich(Review review, UUID userId) {
        List<ReviewVoteRepository.VoteCount> counts = voteRepository
                .countByReviewIdIn(List.of(review.getId()));
        long helpfulCount = counts.isEmpty() ? 0 : counts.get(0).getCount();
        boolean helpful = userId != null && !voteRepository
                .reviewIdsVotedBy(List.of(review.getId()), userId).isEmpty();
        return ReviewResponse.from(review, helpfulCount, helpful);
    }

    /** userId từ SecurityContext (nếu đang đăng nhập), không ném khi guest. */
    private Optional<UUID> currentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof AuthenticatedUser aUser)) {
            return Optional.empty();
        }
        return Optional.of(aUser.id());
    }
}