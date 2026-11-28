package com.bookstore.book.dto;

import com.bookstore.book.Book;
import com.bookstore.common.domain.SyncStatus;
import com.bookstore.common.util.Slugs;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** Ánh xạ entity → DTO chi tiết. */
public final class BookMappers {

    private BookMappers() {
    }

    public static BookDetailResponse toDetail(Book b, BigDecimal ratingAvg, long ratingCount) {
        return toDetail(b, ratingAvg, ratingCount, 0L);
    }

    public static BookDetailResponse toDetail(Book b, BigDecimal ratingAvg, long ratingCount, long soldCount) {
        return new BookDetailResponse(
                b.getId(),
                b.getTitle(),
                b.getSlug(),
                b.getIsbn(),
                b.getDescription(),
                b.getImageUrl(),
                b.getImagePublicId(),
                b.getPrice(),
                b.getQuantity(),
                b.inStock(),
                b.getPublicationYear(),
                b.getAuthor() == null ? null : new BookListResponse.NamedRef(
                        b.getAuthor().getId(), b.getAuthor().getName()),
                b.getPublisher() == null ? null : new BookListResponse.NamedRef(
                        b.getPublisher().getId(), b.getPublisher().getName()),
                b.getCategory() == null ? null : new BookListResponse.CategoryRef(
                        b.getCategory().getId(), b.getCategory().getName(), b.getCategory().getSlug()),
                b.getLevel() == null ? null : b.getLevel().name(),
                b.getAgeRange(),
                new BookDetailResponse.AiMetadata(
                        copyList(b.getTopics()),
                        copyList(b.getPurposes()),
                        copyList(b.getTargetReaders()),
                        copyList(b.getTags())),
                b.isActive(),
                b.getSyncStatus() == null ? SyncStatus.PENDING : b.getSyncStatus(),
                ratingAvg == null ? BigDecimal.ZERO : ratingAvg,
                ratingCount,
                b.getCreatedAt(),
                b.getUpdatedAt(),
                soldCount);
    }

    /** Tạo slug duy nhất từ title; append hậu tố nếu trùng. */
    public static String slugifyUnique(BookUpsertRequest request, Function<String, Boolean> slugExists) {
        String base = request.slug() == null || request.slug().isBlank()
                ? Slugs.slugify(request.title())
                : Slugs.slugify(request.slug());
        String candidate = base;
        int i = 1;
        while (slugExists.apply(candidate)) {
            candidate = base + "-" + (++i);
        }
        return candidate;
    }

    private static List<String> copyList(List<String> source) {
        return source == null ? List.of() : new ArrayList<>(source);
    }
}