package com.bookstore.review;

import com.bookstore.common.dto.PageResponse;
import com.bookstore.common.security.CurrentUser;
import com.bookstore.review.dto.ReviewEligibilityResponse;
import com.bookstore.review.dto.ReviewHelpfulResponse;
import com.bookstore.review.dto.ReviewRequest;
import com.bookstore.review.dto.ReviewResponse;
import com.bookstore.review.dto.ReviewSummaryResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Đánh giá sách (docs/07 §4.4). */
@RestController
@Tag(name = "Reviews", description = "Đánh giá sách — public xem, CUSTOMER viết (hiển thị ngay), chủ bài/admin xoá")
public class ReviewController {

    private final ReviewService reviewService;

    public ReviewController(ReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @Operation(summary = "Xem đánh giá đã duyệt của sách (public, lọc theo số sao)")
    @GetMapping("/api/books/{bookId}/reviews")
    public PageResponse<ReviewResponse> bookReviews(@PathVariable UUID bookId,
                                                    @RequestParam(defaultValue = "1") int page,
                                                    @RequestParam(defaultValue = "20") int size,
                                                    @RequestParam(required = false) Integer rating) {
        return reviewService.approvedByBook(bookId, page, size, rating);
    }

    @Operation(summary = "Tổng hợp điểm + histogram 1–5 sao của sách (public)")
    @GetMapping("/api/books/{bookId}/reviews/summary")
    public ReviewSummaryResponse summary(@PathVariable UUID bookId) {
        return reviewService.summary(bookId);
    }

    @Operation(summary = "Bình chọn 'Hữu ích' cho đánh giá (toggle, CUSTOMER)")
    @PostMapping("/api/reviews/{reviewId}/helpful")
    public ReviewHelpfulResponse toggleHelpful(@PathVariable UUID reviewId) {
        return reviewService.toggleHelpful(CurrentUser.id(), reviewId);
    }

    @Operation(summary = "Kiểm tra quyền đánh giá sách của người dùng hiện tại")
    @GetMapping("/api/books/{bookId}/reviews/eligibility")
    public ReviewEligibilityResponse eligibility(@PathVariable UUID bookId) {
        return reviewService.checkEligibility(bookId);
    }

    @Operation(summary = "Đánh giá được duyệt gần nhất (public, dùng cho testimonials)")
    @GetMapping("/api/reviews/latest")
    public List<ReviewResponse> latest(@RequestParam(defaultValue = "4") int limit) {
        return reviewService.latestApproved(Math.min(Math.max(limit, 1), 12));
    }

    @Operation(summary = "Viết đánh giá (CUSTOMER, cần có đơn chứa sách không CANCELLED)")
    @PostMapping("/api/books/{bookId}/reviews")
    public ResponseEntity<ReviewResponse> create(@PathVariable UUID bookId,
                                                 @Valid @RequestBody ReviewRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(reviewService.create(CurrentUser.id(), bookId, request));
    }

    @Operation(summary = "Xoá đánh giá (chủ bài hoặc admin)")
    @DeleteMapping("/api/reviews/{reviewId}")
    public ResponseEntity<Void> delete(@PathVariable UUID reviewId) {
        reviewService.delete(reviewId, CurrentUser.id(), CurrentUser.isAdmin());
        return ResponseEntity.noContent().build();
    }
}