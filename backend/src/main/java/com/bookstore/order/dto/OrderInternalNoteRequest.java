package com.bookstore.order.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Nội dung ghi chú nội bộ do admin gõ. */
public record OrderInternalNoteRequest(
        @NotBlank(message = "Ghi chú không được để trống")
        @Size(max = 1000, message = "Ghi chú tối đa 1000 ký tự")
        String content
) {
}
