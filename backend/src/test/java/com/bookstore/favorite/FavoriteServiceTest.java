package com.bookstore.favorite;

import com.bookstore.book.Book;
import com.bookstore.book.BookLevel;
import com.bookstore.book.BookRepository;
import com.bookstore.book.dto.BookListResponse;
import com.bookstore.common.exception.NotFoundException;
import com.bookstore.favorite.dto.FavoriteCountResponse;
import com.bookstore.favorite.dto.FavoriteResponse;
import com.bookstore.favorite.dto.FavoriteStatusResponse;
import com.bookstore.review.ReviewRepository;
import com.bookstore.review.ReviewStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FavoriteServiceTest {

    @Mock
    private FavoriteRepository favoriteRepository;

    @Mock
    private BookRepository bookRepository;

    @Mock
    private ReviewRepository reviewRepository;

    private FavoriteService service;

    @BeforeEach
    void setUp() {
        service = new FavoriteService(favoriteRepository, bookRepository, reviewRepository);
    }

    private Book book(UUID id, String title, int quantity) {
        Book b = new Book();
        b.setId(id);
        b.setTitle(title);
        b.setSlug(title.toLowerCase().replace(' ', '-'));
        b.setImageUrl("https://img.test/" + id + ".jpg");
        b.setPrice(new BigDecimal("120000"));
        b.setQuantity(quantity);
        b.setLevel(BookLevel.BEGINNER);
        b.setActive(true);
        b.setDeleted(false);
        return b;
    }

    private ReviewRepository.RatingAggregate aggregate(UUID bookId, String avg, long count) {
        return new ReviewRepository.RatingAggregate() {
            @Override
            public UUID getBookId() {
                return bookId;
            }

            @Override
            public java.math.BigDecimal getAvgRating() {
                return new java.math.BigDecimal(avg);
            }

            @Override
            public long getRatingCount() {
                return count;
            }
        };
    }

    @Test
    void listMapsFavoritesWithRatingsInStoredOrder() {
        UUID bookId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        Favorite favorite = new Favorite(userId, bookId);

        when(favoriteRepository.findByUserIdOrderByCreatedAtDesc(userId)).thenReturn(List.of(favorite));
        Book book = book(bookId, "Django cho nguoi moi", 5);
        when(bookRepository.findActiveByIds(anyCollection())).thenReturn(List.of(book));
        when(reviewRepository.findApprovedStats(anyCollection(), any(ReviewStatus.class)))
                .thenReturn(List.of(aggregate(bookId, "4.5", 7)));

        List<FavoriteResponse> result = service.list(userId);

        assertThat(result).hasSize(1);
        FavoriteResponse response = result.get(0);
        assertThat(response.bookId()).isEqualTo(bookId);
        assertThat(response.book().title()).isEqualTo("Django cho nguoi moi");
        assertThat(response.book().ratingAvg()).isEqualByComparingTo("4.5");
        assertThat(response.book().ratingCount()).isEqualTo(7);
        assertThat(response.book().inStock()).isTrue();
    }

    @Test
    void listSkipsBooksNoLongerActiveOrDeleted() {
        UUID bookId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        Favorite favorite = new Favorite(userId, bookId);

        when(favoriteRepository.findByUserIdOrderByCreatedAtDesc(userId)).thenReturn(List.of(favorite));
        when(bookRepository.findActiveByIds(anyCollection())).thenReturn(List.of());

        List<FavoriteResponse> result = service.list(userId);

        assertThat(result).isEmpty();
        verify(reviewRepository, never()).findApprovedStats(anyCollection(), any(ReviewStatus.class));
    }

    @Test
    void countDelegatesToRepository() {
        UUID userId = UUID.randomUUID();
        when(favoriteRepository.countActiveByUserId(userId)).thenReturn(3L);

        FavoriteCountResponse result = service.count(userId);

        assertThat(result.count()).isEqualTo(3);
    }

    @Test
    void statusReportsNotFavoritedWhenMissing() {
        UUID userId = UUID.randomUUID();
        UUID bookId = UUID.randomUUID();
        when(favoriteRepository.existsById(any(Favorite.FavoriteId.class))).thenReturn(false);
        when(favoriteRepository.countActiveByUserId(userId)).thenReturn(2L);

        FavoriteStatusResponse result = service.status(userId, bookId);

        assertThat(result.favorited()).isFalse();
        assertThat(result.count()).isEqualTo(2);
    }

    @Test
    void addIsIdempotentWhenAlreadyFavorited() {
        UUID userId = UUID.randomUUID();
        UUID bookId = UUID.randomUUID();
        Book book = book(bookId, "Clean Code", 3);

        when(bookRepository.findActiveById(bookId)).thenReturn(java.util.Optional.of(book));
        when(favoriteRepository.existsById(any(Favorite.FavoriteId.class))).thenReturn(true);
        when(favoriteRepository.countActiveByUserId(userId)).thenReturn(1L);

        FavoriteStatusResponse result = service.add(userId, bookId);

        assertThat(result.favorited()).isTrue();
        verify(favoriteRepository, never()).save(any(Favorite.class));
    }

    @Test
    void addPersistsNewFavoriteAndReflectedInCount() {
        UUID userId = UUID.randomUUID();
        UUID bookId = UUID.randomUUID();
        Book book = book(bookId, "DSA", 4);

        when(bookRepository.findActiveById(bookId)).thenReturn(java.util.Optional.of(book));
        when(favoriteRepository.existsById(new Favorite.FavoriteId(userId, bookId)))
                .thenReturn(false, true);
        when(favoriteRepository.countActiveByUserId(userId)).thenReturn(1L);

        FavoriteStatusResponse result = service.add(userId, bookId);

        assertThat(result.favorited()).isTrue();
        assertThat(result.count()).isEqualTo(1);
        verify(favoriteRepository).save(any(Favorite.class));
    }

    @Test
    void addThrowsNotFoundExceptionForUnknownBook() {
        UUID userId = UUID.randomUUID();
        UUID bookId = UUID.randomUUID();
        when(bookRepository.findActiveById(bookId)).thenReturn(java.util.Optional.empty());

        assertThatThrownBy(() -> service.add(userId, bookId))
                .isInstanceOf(NotFoundException.class);
        verify(favoriteRepository, never()).save(any(Favorite.class));
    }

    @Test
    void removeDeletesByIdAndReportsFalse() {
        UUID userId = UUID.randomUUID();
        UUID bookId = UUID.randomUUID();
        when(favoriteRepository.countActiveByUserId(userId)).thenReturn(0L);

        FavoriteStatusResponse result = service.remove(userId, bookId);

        assertThat(result.favorited()).isFalse();
        assertThat(result.count()).isZero();
        verify(favoriteRepository).deleteById(new Favorite.FavoriteId(userId, bookId));
    }

    @Test
    void listReturnsEmptyWhenNothingStored() {
        UUID userId = UUID.randomUUID();
        when(favoriteRepository.findByUserIdOrderByCreatedAtDesc(userId)).thenReturn(Collections.emptyList());

        List<FavoriteResponse> result = service.list(userId);

        assertThat(result).isEmpty();
    }
}