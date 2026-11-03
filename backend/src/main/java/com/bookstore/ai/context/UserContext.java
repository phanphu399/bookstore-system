package com.bookstore.ai.context;

import java.util.List;

/**
 * Thông tin cá nhân cơ bản và sở thích của người dùng đang đăng nhập, đưa vào prompt
 * để AI cá nhân hoá và hiểu rõ người dùng: họ tên, email, sđt, vai trò, thể loại yêu thích,
 * kỹ năng quan tâm, trình độ đọc.
 * Tuyệt đối không chứa mật khẩu hay dữ liệu thẻ ngân hàng.
 */
public record UserContext(
        String fullName,
        String email,
        String phone,
        boolean admin,
        List<String> preferredCategories,
        List<String> interestedSkills,
        String readingLevel,
        String bio
) {

    public UserContext(String fullName, boolean admin) {
        this(fullName, null, null, admin, List.of(), List.of(), null, null);
    }

    public static UserContext empty() {
        return new UserContext(null, null, null, false, List.of(), List.of(), null, null);
    }

    /** Dòng mô tả chi tiết để nhét vào user prompt (USER_PROFILE). */
    public String toProfileLine() {
        String name = fullName == null || fullName.isBlank() ? "Khách" : fullName.trim();
        String role = admin ? "Quản trị viên" : "Khách hàng";
        StringBuilder sb = new StringBuilder();
        sb.append("Tên: ").append(name).append(", Vai trò: ").append(role);
        if (email != null && !email.isBlank()) {
            sb.append(", Email: ").append(email.trim());
        }
        if (phone != null && !phone.isBlank()) {
            sb.append(", Số điện thoại: ").append(phone.trim());
        }
        if (readingLevel != null && !readingLevel.isBlank()) {
            sb.append(", Trình độ đọc: ").append(readingLevel.trim());
        }
        if (preferredCategories != null && !preferredCategories.isEmpty()) {
            sb.append(", Thể loại yêu thích: ").append(String.join(", ", preferredCategories));
        }
        if (interestedSkills != null && !interestedSkills.isEmpty()) {
            sb.append(", Kỹ năng quan tâm: ").append(String.join(", ", interestedSkills));
        }
        if (bio != null && !bio.isBlank()) {
            sb.append(", Giới thiệu: ").append(bio.trim());
        }
        return sb.toString();
    }
}