package com.bookstore.favorite;

import com.bookstore.book.Book;
import com.bookstore.book.BookRepository;
import com.bookstore.book.dto.BookListResponse;
import com.bookstore.common.exception.NotFoundException;
import com.bookstore.favorite.dto.FavoriteCountResponse;
import com.bookstore.favorite.dto.FavoriteResponse;
import com.bookstore.favorite.dto.FavoriteStatusResponse;
import com.bookstore.review.ReviewRepository;
import com.bookstore.review.ReviewStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class FavoriteService {

    private final FavoriteRepository favoriteRepository;
    private final BookRepository bookRepository;
    private final ReviewRepository reviewRepository;

    public FavoriteService(FavoriteRepository favoriteRepository,
                           BookRepository bookRepository,
                           ReviewRepository reviewRepository) {
        this.favoriteRepository = favoriteRepository;
        this.bookRepository = bookRepository;
        this.reviewRepository = reviewRepository;
    }

    @Transactional(readOnly = true)
    public List<FavoriteResponse> list(UUID userId) {
        List<Favorite> favorites = favoriteRepository.findByUserIdOrderByCreatedAtDesc(userId);
        if (favorites.isEmpty()) {
            return List.of();
        }
        Map<UUID, Favorite> byBookId = favorites.stream()
                .collect(Collectors.toMap(Favorite::getBookId, Function.identity()));
        Map<UUID, Book> books = bookRepository.findActiveByIds(byBookId.keySet()).stream()
                .collect(Collectors.toMap(Book::getId, Function.identity()));
        if (books.isEmpty()) {
            return List.of();
        }
        Map<UUID, ReviewRepository.RatingAggregate> stats = reviewRepository
                .findApprovedStats(books.keySet(), ReviewStatus.APPROVED).stream()
                .collect(Collectors.toMap(ReviewRepository.RatingAggregate::getBookId, Function.identity()));

        return favorites.stream()
                .map(favorite -> {
                    Book book = books.get(favorite.getBookId());
                    if (book == null) {
                        return null;
                    }
                    ReviewRepository.RatingAggregate aggregate = stats.get(book.getId());
                    BookListResponse bookResponse = BookListResponse.fromEntity(book,
                            aggregate == null ? null : aggregate.getAvgRating(),
                            aggregate == null ? 0 : aggregate.getRatingCount());
                    return new FavoriteResponse(book.getId(), bookResponse, favorite.getCreatedAt());
                })
                .filter(Objects::nonNull)
                .toList();
    }

    @Transactional(readOnly = true)
    public FavoriteCountResponse count(UUID userId) {
        return new FavoriteCountResponse(favoriteRepository.countActiveByUserId(userId));
    }

    @Transactional(readOnly = true)
    public FavoriteStatusResponse status(UUID userId, UUID bookId) {
        return new FavoriteStatusResponse(
                favoriteRepository.existsById(new Favorite.FavoriteId(userId, bookId)),
                favoriteRepository.countActiveByUserId(userId));
    }

    @Transactional
    public FavoriteStatusResponse add(UUID userId, UUID bookId) {
        Book book = bookRepository.findActiveById(bookId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy sách đang bán."));
        Favorite.FavoriteId id = new Favorite.FavoriteId(userId, book.getId());
        if (!favoriteRepository.existsById(id)) {
            favoriteRepository.save(new Favorite(userId, book.getId()));
        }
        return status(userId, book.getId());
    }

    @Transactional
    public FavoriteStatusResponse remove(UUID userId, UUID bookId) {
        favoriteRepository.deleteById(new Favorite.FavoriteId(userId, bookId));
        return status(userId, bookId);
    }
}