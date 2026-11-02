package com.bookstore.author.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AuthorUpsertRequest(
        @NotBlank(message = "Tên tác giả không được để trống")
        @Size(max = 255, message = "Tên tác giả tối đa 255 ký tự")
        String name,

        String bio,

        @Size(max = 100, message = "Quốc gia tối đa 100 ký tự")
        String country,

        @Min(value = 1000, message = "Năm sinh phải từ 1000 trở lên")
        @Max(value = 2100, message = "Năm sinh không vượt quá 2100")
        Integer birthYear,

        @Min(value = 1000, message = "Năm mất phải từ 1000 trở lên")
        @Max(value = 2100, message = "Năm mất không vượt quá 2100")
        Integer deathYear,

        @Size(max = 500, message = "Ảnh tác giả tối đa 500 ký tự")
        String photoUrl,

        @Size(max = 500, message = "Website tối đa 500 ký tự")
        String website
) {

    @AssertTrue(message = "Năm mất phải sau hoặc bằng năm sinh")
    public boolean isYearRangeValid() {
        return birthYear == null || deathYear == null || deathYear >= birthYear;
    }
}