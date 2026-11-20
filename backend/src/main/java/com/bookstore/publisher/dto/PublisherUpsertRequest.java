package com.bookstore.publisher.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record PublisherUpsertRequest(
        @NotBlank(message = "Tên NXB không được để trống")
        @Size(max = 255, message = "Tên NXB tối đa 255 ký tự")
        String name,

        String address,

        @Size(max = 500, message = "Website tối đa 500 ký tự")
        String website,

        @Size(max = 50, message = "Số điện thoại tối đa 50 ký tự")
        String phone,

        @Size(max = 255, message = "Email tối đa 255 ký tự")
        @Email(message = "Email không hợp lệ")
        // @Email từ chối chuỗi rỗng; cho phép rỗng để client gửi "" thay vì null.
        @Pattern(regexp = "^$|^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$", message = "Email không hợp lệ")
        String email,

        String description,

        @Size(max = 100, message = "Quốc gia tối đa 100 ký tự")
        String country,

        @Size(max = 500, message = "Logo tối đa 500 ký tự")
        String logoUrl,

        @Min(value = 1000, message = "Năm thành lập phải từ 1000 trở lên")
        @Max(value = 2100, message = "Năm thành lập không vượt quá 2100")
        Integer foundedYear
) {
}
