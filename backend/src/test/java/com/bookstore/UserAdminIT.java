package com.bookstore;

import com.bookstore.support.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Hồ sơ người dùng + quản trị tài khoản (docs/03 UC-USER-04, UC-ADM-05). */
class UserAdminIT extends AbstractIntegrationTest {

    @Test
    @DisplayName("Khách cập nhật hồ sơ + đổi mật khẩu rồi đăng nhập lại")
    void profileAndPassword() {
        String email = uniqueEmail("profile");
        String token = registerAndGetToken(email, "Secret123", "Tên Cũ");

        ResponseEntity<String> updated = put("/api/me",
                Map.of("fullName", "Tên Mới", "phone", "0912345678"), token);
        assertThat(updated.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(json(updated).get("fullName").asText()).isEqualTo("Tên Mới");

        ResponseEntity<String> changed = put("/api/me/password",
                Map.of("currentPassword", "Secret123", "newPassword", "NewSecret456"), token);
        assertThat(changed.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

        assertThat(post("/api/auth/login", Map.of("email", email, "password", "Secret123"), null)
                .getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(post("/api/auth/login", Map.of("email", email, "password", "NewSecret456"), null)
                .getStatusCode()).isEqualTo(HttpStatus.OK);

        ResponseEntity<String> wrongCurrent = put("/api/me/password",
                Map.of("currentPassword", "sai", "newPassword", "Another123"), token);
        assertThat(wrongCurrent.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    @DisplayName("Admin tạo user, tìm kiếm, khoá/mở khoá và xoá mềm")
    void adminUserManagement() {
        String admin = adminToken();
        String email = uniqueEmail("managed");

        ResponseEntity<String> created = post("/api/users", Map.of(
                "email", email, "password", "Secret123",
                "fullName", "Managed User", "roleCode", "CUSTOMER"), admin);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        String userId = json(created).get("id").asText();

        assertThat(json(created).get("roles").toString()).contains("CUSTOMER");

        ResponseEntity<String> search = get("/api/users?query=" + email, admin);
        assertThat(search.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(json(search).get("items").size()).isEqualTo(1);

        assertThat(get("/api/users/" + userId, admin).getStatusCode()).isEqualTo(HttpStatus.OK);

        assertThat(patch("/api/users/" + userId + "/lock", null, admin).getStatusCode())
                .isEqualTo(HttpStatus.NO_CONTENT);
        ResponseEntity<String> locked = post("/api/auth/login", Map.of("email", email, "password", "Secret123"), null);
        assertThat(locked.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        assertThat(patch("/api/users/" + userId + "/unlock", null, admin).getStatusCode())
                .isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(post("/api/auth/login", Map.of("email", email, "password", "Secret123"), null)
                .getStatusCode()).isEqualTo(HttpStatus.OK);

        assertThat(delete("/api/users/" + userId, admin).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
        assertThat(post("/api/auth/login", Map.of("email", email, "password", "Secret123"), null)
                .getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);

        assertThat(post("/api/users", Map.of(
                "email", uniqueEmail("rolefail"), "password", "Secret123",
                "fullName", "Bad Role", "roleCode", "SUPERADMIN"), admin).getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    @DisplayName("User thường không truy cập được API quản trị người dùng")
    void userCannotAccessAdminUsers() {
        String customer = registerAndGetToken(uniqueEmail("noc"), "Secret123", "No Access");
        assertThat(get("/api/users", customer).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(post("/api/users", Map.of(
                "email", uniqueEmail("x"), "password", "Secret123",
                "fullName", "X", "roleCode", "CUSTOMER"), customer).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);
    }
}
