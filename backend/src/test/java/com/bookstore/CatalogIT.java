package com.bookstore;

import com.bookstore.support.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Catalog: browse/FTS/filter/sort/detail/related + CRUD danh mục (docs/07 §3). */
class CatalogIT extends AbstractIntegrationTest {

    @Test
    @DisplayName("GET /api/books trả PageResponse {items,...} từ seed 40+ sách")
    void browsePaged() {
        ResponseEntity<String> response = get("/api/books?page=1&size=10", null);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode body = json(response);
        assertThat(body.get("items").isArray()).isTrue();
        assertThat(body.get("items").size()).isEqualTo(10);
        assertThat(body.get("page").asInt()).isEqualTo(1);
        assertThat(body.get("size").asInt()).isEqualTo(10);
        assertThat(body.get("totalElements").asLong()).isGreaterThanOrEqualTo(40);
        assertThat(body.get("totalPages").asInt()).isGreaterThanOrEqualTo(4);

        JsonNode first = body.get("items").get(0);
        assertThat(first.get("title").asText()).isNotBlank();
        assertThat(first.has("price")).isTrue();
        assertThat(first.has("inStock")).isTrue();
        assertThat(first.has("ratingAvg")).isTrue();
    }

    @Test
    @DisplayName("FTS: q=tự nhiên trả kết quả; sort price_asc tăng dần")
    void searchAndSort() {
        ResponseEntity<String> search = get("/api/books?q=java&sort=relevance", null);
        assertThat(search.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode items = json(search).get("items");
        assertThat(items.isArray()).isTrue();

        ResponseEntity<String> asc = get("/api/books?sort=price_asc&size=20", null);
        JsonNode ascItems = json(asc).get("items");
        BigDecimal previous = BigDecimal.ZERO;
        for (JsonNode item : ascItems) {
            BigDecimal price = item.get("price").decimalValue();
            assertThat(price).isGreaterThanOrEqualTo(previous);
            previous = price;
        }

        // Sort lạ không phải 400: BookController cố ý bền vững với URL dán tay —
        // trả về giá trị mặc định (newest) thay vì làm trắng trang (xem parseSort).
        ResponseEntity<String> unknownSort = get("/api/books?sort=khong-ton-tai&size=5", null);
        assertThat(unknownSort.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(json(unknownSort).get("items").isArray()).isTrue();
    }

    @Test
    @DisplayName("Filter categoryId chỉ trả sách thuộc danh mục")
    void filterByCategory() {
        JsonNode categories = json(get("/api/categories", null));
        assertThat(categories.isArray()).isTrue();
        assertThat(categories.size()).isGreaterThanOrEqualTo(10);
        UUID categoryId = UUID.fromString(categories.get(0).get("id").asText());

        JsonNode items = json(get("/api/books?categoryId=" + categoryId + "&size=50", null)).get("items");
        assertThat(items.size()).isGreaterThan(0);
        for (JsonNode item : items) {
            assertThat(item.get("category").get("id").asText()).isEqualTo(categoryId.toString());
        }
    }

    @Test
    @DisplayName("Detail theo id và slug; 404 cho id lạ; related <= 8")
    void detailAndRelated() {
        JsonNode first = json(get("/api/books?size=1", null)).get("items").get(0);
        String id = first.get("id").asText();
        String slug = first.get("slug").asText();

        ResponseEntity<String> byId = get("/api/books/" + id, null);
        assertThat(byId.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(json(byId).get("title").asText()).isEqualTo(first.get("title").asText());
        assertThat(json(byId).get("aiMetadata").get("topics").isArray()).isTrue();

        ResponseEntity<String> bySlug = get("/api/books/" + slug, null);
        assertThat(bySlug.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(json(bySlug).get("id").asText()).isEqualTo(id);

        assertThat(get("/api/books/" + UUID.randomUUID(), null).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);

        JsonNode related = json(get("/api/books/" + id + "/related", null));
        assertThat(related.isArray()).isTrue();
        assertThat(related.size()).isLessThanOrEqualTo(8);
    }

    @Test
    @DisplayName("Danh mục: ghi cần quyền; admin tạo được, trùng tên 409")
    void categoryWriteAuthorization() {
        String customer = registerAndGetToken(uniqueEmail("cat"), "Secret123", "Cat");

        assertThat(post("/api/categories", Map.of("name", "X"), null).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(post("/api/categories", Map.of("name", "X"), customer).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);

        String admin = adminToken();
        String name = "Danh mục Test " + UUID.randomUUID().toString().substring(0, 6);
        ResponseEntity<String> created = post("/api/categories", Map.of("name", name, "description", "demo"), admin);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(json(created).get("slug").asText()).isNotBlank();

        ResponseEntity<String> duplicate = post("/api/categories", Map.of("name", name), admin);
        assertThat(duplicate.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    @DisplayName("Danh mục: trùng tên bỏ qua khác hoa/thường và khoảng trắng thừa")
    void categoryDuplicateNameIgnoringCaseAndSpaces() {
        String admin = adminToken();
        String name = "Danh mục Hoa Thường " + UUID.randomUUID().toString().substring(0, 6);
        assertThat(post("/api/categories", Map.of("name", name), admin).getStatusCode())
                .isEqualTo(HttpStatus.CREATED);

        StringBuilder khac = new StringBuilder(name.toUpperCase());
        khac.insert(0, "   ").append("   ");
        ResponseEntity<String> duplicate = post("/api/categories", Map.of("name", khac.toString()), admin);
        assertThat(duplicate.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    @DisplayName("Danh mục: không tạo được vòng cha-con A → B → C → A")
    void categoryRejectsParentCycle() {
        String admin = adminToken();
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        ResponseEntity<String> parent = post("/api/categories", Map.of("name", "Cha " + suffix), admin);
        ResponseEntity<String> child = post("/api/categories",
                Map.of("name", "Con " + suffix, "parentId", json(parent).get("id").asText()), admin);
        assertThat(child.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        // A (cha) -> C (con của A) sẽ tạo vòng A → B → A, phải bị chặn 409.
        ResponseEntity<String> cycle = put("/api/categories/" + json(parent).get("id").asText(),
                Map.of("name", "Cha " + suffix, "parentId", json(child).get("id").asText()), admin);
        assertThat(cycle.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    @DisplayName("Danh mục: xoá thì bị chặn nếu còn danh mục con")
    void categoryDeleteBlockedWhenHasChildren() {
        String admin = adminToken();
        String suffix = UUID.randomUUID().toString().substring(0, 6);
        ResponseEntity<String> parent = post("/api/categories", Map.of("name", "Cha Xoá " + suffix), admin);
        post("/api/categories",
                Map.of("name", "Con Xoá " + suffix, "parentId", json(parent).get("id").asText()), admin);

        ResponseEntity<String> blocked = delete("/api/categories/" + json(parent).get("id").asText(), admin);
        assertThat(blocked.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    }

    @Test
    @DisplayName("Authors/Publishers public, phân trang")
    void authorsAndPublishers() {
        ResponseEntity<String> authors = get("/api/authors?size=5", null);
        assertThat(authors.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(json(authors).get("items").size()).isGreaterThan(0);

        ResponseEntity<String> publishers = get("/api/publishers?size=5", null);
        assertThat(publishers.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(json(publishers).get("items").size()).isGreaterThan(0);
    }

    @Test
    @DisplayName("Hồ sơ tác giả: lưu và trả lại năm sinh/năm mất/ảnh/website")
    void authorProfileRoundTrip() {
        String admin = adminToken();
        String suffix = UUID.randomUUID().toString().substring(0, 8);

        ResponseEntity<String> created = post("/api/authors", Map.of(
                "name", "Tác giả hồ sơ " + suffix,
                "country", "Việt Nam",
                "birthYear", 1975,
                "deathYear", 2020,
                "photoUrl", "https://example.com/anh.jpg",
                "website", "https://example.com"), admin);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        JsonNode body = json(created);
        assertThat(body.get("birthYear").asInt()).isEqualTo(1975);
        assertThat(body.get("deathYear").asInt()).isEqualTo(2020);
        assertThat(body.get("photoUrl").asText()).isEqualTo("https://example.com/anh.jpg");
        assertThat(body.get("website").asText()).isEqualTo("https://example.com");

        String id = body.get("id").asText();
        assertThat(json(get("/api/authors/" + id, null)).get("birthYear").asInt()).isEqualTo(1975);

        ResponseEntity<String> updated = put("/api/authors/" + id, Map.of(
                "name", "Tác giả hồ sơ " + suffix,
                "bio", "tiểu sử rút gọn",
                "deathYear", 2021), admin);
        assertThat(updated.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode afterUpdate = json(updated);
        assertThat(afterUpdate.get("deathYear").asInt()).isEqualTo(2021);
        // Jackson bỏ field null (default-property-inclusion: non_null) => node trả về null.
        assertThat(afterUpdate.get("birthYear")).isNull();
        assertThat(afterUpdate.get("bio").asText()).isEqualTo("tiểu sử rút gọn");

        assertThat(delete("/api/authors/" + id, admin).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    }

    @Test
    @DisplayName("Tác giả: năm mất trước năm sinh và năm ngoài khoảng đều 400")
    void authorRejectsInvalidYears() {
        String admin = adminToken();
        String suffix = UUID.randomUUID().toString().substring(0, 8);

        assertThat(post("/api/authors", Map.of(
                "name", "Năm sai " + suffix, "birthYear", 1800, "deathYear", 1700), admin)
                .getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        assertThat(post("/api/authors", Map.of(
                "name", "Năm ngoai khoang " + suffix, "birthYear", 900), admin)
                .getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    @DisplayName("Hồ sơ NXB: lưu và trả lại năm thành lập/liên hệ/mô tả/logo")
    void publisherProfileRoundTrip() {
        String admin = adminToken();
        String suffix = UUID.randomUUID().toString().substring(0, 8);

        ResponseEntity<String> created = post("/api/publishers", Map.of(
                "name", "NXB hồ sơ " + suffix,
                "address", "Hà Nội",
                "foundedYear", 1994,
                "phone", "024 3822 9999",
                "email", "contact@example.com",
                "description", "mô tả nhà xuất bản",
                "country", "Việt Nam",
                "logoUrl", "https://example.com/logo.png"), admin);
        assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        JsonNode body = json(created);
        assertThat(body.get("foundedYear").asInt()).isEqualTo(1994);
        assertThat(body.get("phone").asText()).isEqualTo("024 3822 9999");
        assertThat(body.get("email").asText()).isEqualTo("contact@example.com");
        assertThat(body.get("description").asText()).isEqualTo("mô tả nhà xuất bản");
        assertThat(body.get("country").asText()).isEqualTo("Việt Nam");
        assertThat(body.get("logoUrl").asText()).isEqualTo("https://example.com/logo.png");

        String id = body.get("id").asText();
        assertThat(json(get("/api/publishers/" + id, null)).get("foundedYear").asInt()).isEqualTo(1994);

        ResponseEntity<String> updated = put("/api/publishers/" + id,
                Map.of("name", "NXB hồ sơ " + suffix, "country", "Hoa Kỳ"), admin);
        assertThat(updated.getStatusCode()).isEqualTo(HttpStatus.OK);
        JsonNode afterUpdate = json(updated);
        assertThat(afterUpdate.get("country").asText()).isEqualTo("Hoa Kỳ");
        assertThat(afterUpdate.get("foundedYear")).isNull();

        assertThat(delete("/api/publishers/" + id, admin).getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    }

    @Test
    @DisplayName("NXB: năm thành lập ngoài khoảng 1000-2100 và email sai đều 400")
    void publisherRejectsInvalidFoundedYear() {
        String admin = adminToken();
        assertThat(post("/api/publishers",
                Map.of("name", "NXB năm sai " + UUID.randomUUID().toString().substring(0, 8), "foundedYear", 999),
                admin).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        assertThat(post("/api/publishers",
                Map.of("name", "NXB email sai " + UUID.randomUUID().toString().substring(0, 8),
                        "email", "khong-phai-email"),
                admin).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }
}
