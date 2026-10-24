package com.bookstore.common.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

/**
 * Response list chuẩn hoá (docs/07 §1): {@code {items, page, size, totalElements, totalPages}}.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PageResponse<T>(
        List<T> items,
        int page,
        int size,
        long totalElements,
        int totalPages
) {

    public static <E, D> PageResponse<D> from(Page<E> source, Function<E, D> mapper) {
        return new PageResponse<>(
                source.getContent().stream().map(mapper).toList(),
                source.getNumber() + 1,
                source.getSize(),
                source.getTotalElements(),
                source.getTotalPages());
    }

    public static <T> PageResponse<T> of(List<T> items, int page, int size,
                                         long totalElements, int totalPages) {
        return new PageResponse<>(items, page, size, totalElements, totalPages);
    }
}