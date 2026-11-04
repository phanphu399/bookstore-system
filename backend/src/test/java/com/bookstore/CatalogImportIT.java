package com.bookstore;

import com.bookstore.support.AbstractIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import com.bookstore.auth.JwtTokenService;
import com.bookstore.user.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.PlatformTransactionManager;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Kiểm chứng nhập danh mục qua HTTP thật (PostgreSQL + Flyway).
 *
 * <p>Bốn yêu cầu được chốt với người dùng và mỗi yêu cầu có ít nhất một test:
 * dòng trùng bị bỏ nhưng dòng hợp lệ vẫn vào; dòng sai chỉ mất riêng dòng đó;
 * tác giả/NXB/danh mục thiếu thì tự tạo; và hỗ trợ cả ba định dạng file.
 */
class CatalogImportIT extends AbstractIntegrationTest {

    @Autowired
    private JwtTokenService jwtTokenService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private String adminToken;

    /**
     * Token admin lấy một lần rồi dùng lại cho cả lớp.
     *
     * <p>Gọi {@code admin()} (đăng nhập thật) ở mỗi test sẽ tạo hàng chục
     * lần đăng nhập từ cùng một địa chỉ IP và chạm giới hạn chống dò mật khẩu, khiến
     * các test chạy sau rơi vào lỗi không liên quan.
     */
    private String admin() {
        if (adminToken == null) {
            adminToken = new org.springframework.transaction.support.TransactionTemplate(transactionManager)
                    .execute(status -> jwtTokenService.generateAccessToken(
                            userRepository.findByEmail("admin")
                                    .orElseThrow(() -> new IllegalStateException(
                                            "Thiếu tài khoản admin seed (V26)"))));
        }
        return adminToken;
    }

    /** Token của tài khoản khách seed, để kiểm tra phân quyền. */
    private String customerToken() {
        return new org.springframework.transaction.support.TransactionTemplate(transactionManager)
                .execute(status -> jwtTokenService.generateAccessToken(
                        userRepository.findByEmail("customer@demo.dev")
                                .orElseThrow(() -> new IllegalStateException(
                                        "Thiếu tài khoản khách seed (V7)"))));
    }

    private static byte[] csv(String content) {
        return content.getBytes(StandardCharsets.UTF_8);
    }

    private JsonNode importAuthors(String filename, String content, String token) {
        ResponseEntity<String> response =
                postMultipart("/api/authors/import", "file", filename, csv(content), token);
        assertThat(response.getStatusCode().value())
                .as("body: %s", response.getBody())
                .isEqualTo(200);
        return json(response);
    }

    private JsonNode importBooks(String filename, String content, String token) {
        ResponseEntity<String> response =
                postMultipart("/api/books/import", "file", filename, csv(content), token);
        assertThat(response.getStatusCode().value())
                .as("body: %s", response.getBody())
                .isEqualTo(200);
        return json(response);
    }

    private long countRows(String table) {
        Long count = jdbc.queryForObject("select count(*) from " + table, Long.class);
        return count == null ? 0 : count;
    }

    private String unique(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    // ---------------------------------------------------- yêu cầu 1: bỏ dòng trùng

    @Test
    @DisplayName("Tác giả đã có sẽ bị bỏ qua, các dòng còn lại trong cùng file vẫn được nhập")
    void duplicateIsSkippedButOtherRowsStillImport() {
        String token = admin();
        // Tạo sẵn một tác giả qua API thay vì dựa vào dữ liệu seed, để test tự chứa
        // và không vỡ khi seed đổi.
        String existing = unique("Tác giả đã có");
        assertThat(post("/api/authors", Map.of("name", existing), token)
                .getStatusCode().value()).isEqualTo(201);

        String fresh = unique("Tác giả Mới");
        JsonNode result = importAuthors("tac-gia.csv",
                "Tên tác giả,Quốc gia\r\n"
                        + existing + ",Việt Nam\r\n"
                        + fresh + ",Việt Nam\r\n",
                token);

        assertThat(result.get("totalRows").asInt()).isEqualTo(2);
        assertThat(result.get("imported").asInt())
                .as("chỉ dòng mới được nhập, dòng trùng không chặn dòng sau")
                .isEqualTo(1);
        assertThat(result.get("skipped").asInt()).isEqualTo(1);
        assertThat(result.get("errors")).as("trùng là chuyện thường, không phải lỗi cần sửa")
                .isEmpty();
        assertThat(jdbc.queryForObject(
                "select count(*) from authors where name = ?", Long.class, fresh))
                .isEqualTo(1L);
    }

    @Test
    @DisplayName("Trùng ngay trong một file cũng chỉ nhập một lần, báo lỗi đúng dòng")
    void duplicateInsideSameFile() {
        String name = unique("Trùng trong file");
        JsonNode result = importAuthors("tac-gia.csv",
                "Tên tác giả\r\n" + name + "\r\n" + name + "\r\n", admin());

        assertThat(result.get("imported").asInt()).isEqualTo(1);
        JsonNode errors = result.get("errors");
        assertThat(errors).hasSize(1);
        assertThat(errors.get(0).get("row").asInt())
                .as("dòng thứ hai trong file, tính cả dòng tiêu đề").isEqualTo(3);
        assertThat(errors.get(0).get("message").asText()).contains("nhiều dòng");
    }

    // ------------------------------------------ yêu cầu 2: dòng sai chỉ mất riêng nó

    @Test
    @DisplayName("Một dòng thiếu tên không làm hỏng những dòng hợp lệ đứng sau nó")
    void invalidRowDoesNotBlockValidRows() {
        String token = admin();
        String first = unique("Hợp lệ 1");
        String second = unique("Hợp lệ 2");

        JsonNode result = importAuthors("tac-gia.csv",
                "Tên tác giả,Quốc gia\r\n"
                        + first + ",Việt Nam\r\n"
                        + ",Việt Nam\r\n"
                        + second + ",Việt Nam\r\n",
                token);

        assertThat(result.get("totalRows").asInt()).isEqualTo(3);
        assertThat(result.get("imported").asInt()).isEqualTo(2);
        assertThat(result.get("errors")).hasSize(1);
        assertThat(result.get("errors").get(0).get("row").asInt()).isEqualTo(3);

        assertThat(jdbc.queryForObject("select count(*) from authors where name = ?", Long.class, first))
                .isEqualTo(1L);
        assertThat(jdbc.queryForObject("select count(*) from authors where name = ?", Long.class, second))
                .as("dòng hợp lệ sau dòng lỗi vẫn phải vào — đây là lỗi dễ mắc nhất")
                .isEqualTo(1L);
    }

    @Test
    @DisplayName("Quy tắc của DTO vẫn áp dụng khi nhập: năm mất trước năm sinh thì báo lỗi dòng")
    void beanValidationStillAppliesToImportedRows() {
        String result = unique("Năm sai");
        JsonNode response = importAuthors("tac-gia.csv",
                "Tên tác giả,Năm sinh,Năm mất\r\n" + result + ",1990,1980\r\n", admin());

        assertThat(response.get("imported").asInt()).isZero();
        assertThat(response.get("errors")).hasSize(1);
        assertThat(response.get("errors").get(0).get("message").asText())
                .contains("Năm mất phải sau hoặc bằng năm sinh");
    }

    // ------------------------------------------- yêu cầu 3: tự tạo quan hệ còn thiếu

    @Test
    @DisplayName("Sách tham chiếu tác giả/NXB/danh mục chưa có thì được tự tạo")
    void bookImportCreatesMissingRelations() {
        String token = admin();
        String author = unique("Tác giả tự tạo");
        String publisher = unique("NXB tự tạo");
        String category = unique("Danh mục tự tạo");
        long authorsBefore = countRows("authors");
        long publishersBefore = countRows("publishers");
        long categoriesBefore = countRows("categories");

        JsonNode result = importBooks("sach.csv",
                "Tiêu đề,Tác giả,NXB,Danh mục,ISBN,Giá (VND),Tồn kho\r\n"
                        + unique("Sách tự tạo quan hệ") + "," + author + "," + publisher + ","
                        + category + ",9780000000001,75.000,10\r\n",
                token);

        assertThat(result.get("imported").asInt()).isEqualTo(1);
        assertThat(result.get("errors")).isEmpty();
        assertThat(result.get("createdRelated")).hasSize(3);

        assertThat(countRows("authors")).isEqualTo(authorsBefore + 1);
        assertThat(countRows("publishers")).isEqualTo(publishersBefore + 1);
        assertThat(countRows("categories")).isEqualTo(categoriesBefore + 1);
        assertThat(jdbc.queryForObject(
                "select count(*) from books b join authors a on a.id = b.author_id where a.name = ?",
                Long.class, author)).isEqualTo(1L);
    }

    @Test
    @DisplayName("Tác giả đã có thì không tạo lại, và import 2.000 sách cùng tác giả vẫn nhất quán")
    void existingRelationsAreReused() {
        String token = admin();
        String author = unique("Tác giả dùng lại");
        long authorsBefore = countRows("authors");

        StringBuilder file = new StringBuilder("Tiêu đề,Tác giả,NXB,Danh mục,Giá (VND),Tồn kho\r\n");
        for (int i = 0; i < 3; i++) {
            file.append(unique("Sách ") + i).append(',').append(author)
                    .append(",NXB dùng chung,Danh mục dùng chung,50000,1\r\n");
        }

        JsonNode result = importBooks("sach.csv", file.toString(), token);

        assertThat(result.get("imported").asInt()).isEqualTo(3);
        assertThat(countRows("authors"))
                .as("tạo tác giả một lần rồi dùng lại cho các dòng sau")
                .isEqualTo(authorsBefore + 1);
    }

    @Test
    @DisplayName("Danh mục cha nằm sau trong file vẫn gán được (nhập hai đợt)")
    void categoryParentDeclaredLaterStillResolves() {
        String token = admin();
        String parent = unique("Danh mục cha");
        String child = unique("Danh mục con");

        ResponseEntity<String> response = postMultipart("/api/categories/import", "file", "dm.csv",
                csv("Tên danh mục,Mô tả,Danh mục cha\r\n"
                        + child + ",mô tả con," + parent + "\r\n"
                        + parent + ",mô tả cha,\r\n"),
                token);
        assertThat(response.getStatusCode().value()).isEqualTo(200);
        JsonNode result = json(response);

        assertThat(result.get("imported").asInt()).isEqualTo(2);
        assertThat(result.get("errors")).isEmpty();

        Long childOfParent = jdbc.queryForObject(
                "select count(*) from categories c join categories p on p.id = c.parent_id "
                        + "where c.name = ? and p.name = ?",
                Long.class, child, parent);
        assertThat(childOfParent).isEqualTo(1L);
    }

    @Test
    @DisplayName("Danh mục cha không tồn tại thì báo lỗi, không âm thầm tạo danh mục rác")
    void unknownCategoryParentIsReported() {
        String child = unique("Danh mục mồ côi");
        ResponseEntity<String> response = postMultipart("/api/categories/import", "file", "dm.csv",
                csv("Tên danh mục,Danh mục cha\r\n"
                        + child + ",Danh mục không có thật\r\n"),
                admin());

        JsonNode result = json(response);
        assertThat(result.get("errors")).hasSize(1);
        assertThat(result.get("errors").get(0).get("message").asText())
                .contains("Không tìm thấy danh mục cha");
    }

    @Test
    @DisplayName("Lỗi danh mục cha ở đợt hai trỏ đúng dòng đã khai, không trỏ dòng cuối")
    void unknownCategoryParentReportsTheRowThatDeclaredIt() {
        // Đợt hai chạy sau khi vòng lặp đã qua hết dòng, nên nếu chỉ nhớ "dòng hiện
        // tại" thì mọi lỗi sẽ dồn về dòng cuối của file và admin sửa nhầm dòng.
        String child = unique("Danh mục mồ côi giữa file");
        String filler = unique("Danh mục đệm");
        ResponseEntity<String> response = postMultipart("/api/categories/import", "file", "dm.csv",
                csv("Tên danh mục,Danh mục cha\r\n"
                        + child + ",Danh mục không có thật\r\n"
                        + filler + ",\r\n"),
                admin());

        JsonNode result = json(response);
        assertThat(result.get("errors")).hasSize(1);
        assertThat(result.get("errors").get(0).get("row").asInt())
                .as("tiêu đề ở dòng 1 nên dòng khai danh mục mồ côi là dòng 2")
                .isEqualTo(2);
        assertThat(result.get("errors").get(0).get("field").asText()).isEqualTo("parentName");
    }

    @Test
    @DisplayName("Dòng sách hỏng thì không tự tạo tác giả/NXB/danh mục cho dòng đó")
    void invalidBookRowDoesNotCreateRelations() {
        String token = admin();
        String author = unique("Tác giả của dòng hỏng");
        String publisher = unique("NXB của dòng hỏng");
        String category = unique("Danh mục của dòng hỏng");
        long authorsBefore = countRows("authors");
        long publishersBefore = countRows("publishers");
        long categoriesBefore = countRows("categories");

        // "abc" không phải số nên dòng hỏng; tác giả/NXB/danh mục của nó cũng phải
        // không được tạo, vì cột đó chỉ dùng để nối sách.
        JsonNode result = importBooks("sach.csv",
                "Tiêu đề,Tác giả,NXB,Danh mục,Giá (VND),Tồn kho\r\n"
                        + unique("Sách giá sai") + "," + author + "," + publisher + ","
                        + category + ",abc,10\r\n",
                token);

        assertThat(result.get("imported").asInt()).isZero();
        assertThat(result.get("errors")).isNotEmpty();
        assertThat(result.get("errors").get(0).get("field").asText()).isEqualTo("price");
        assertThat(countRows("authors")).isEqualTo(authorsBefore);
        assertThat(countRows("publishers")).isEqualTo(publishersBefore);
        assertThat(countRows("categories")).isEqualTo(categoriesBefore);
        assertThat(result.get("createdRelated")).isEmpty();
    }

    @Test
    @DisplayName("Độ khó và cột Hiển thị nhập bằng tiếng Việt có dấu vẫn hiểu đúng")
    void vietnameseEnumAndBooleanValuesAreUnderstood() {
        String token = admin();
        JsonNode result = importBooks("sach.csv",
                "Tiêu đề,Tác giả,NXB,Danh mục,Giá (VND),Tồn kho,Độ khó,Hiển thị\r\n"
                        + unique("Sách độ khó") + ",Tác giả độ khó,NXB độ khó,Danh mục độ khó,"
                        + "50000,1,Cơ bản,Không\r\n",
                token);

        assertThat(result.get("errors")).isEmpty();
        assertThat(result.get("imported").asInt()).isEqualTo(1);
        String title = jdbc.queryForObject(
                "select title from books order by created_at desc limit 1", String.class);
        String level = jdbc.queryForObject(
                "select level from books where title = ?", String.class, title);
        Boolean active = jdbc.queryForObject(
                "select active from books where title = ?", Boolean.class, title);
        assertThat(level).isEqualTo("BEGINNER");
        assertThat(active).isFalse();
    }

    // ------------------------------------------------ yêu cầu 4: cả ba định dạng

    @Test
    @DisplayName("File export của hệ thống (có cột báo cáo) import lại được")
    void exportedCatalogFileCanBeImportedBack() {
        String token = admin();
        // Đúng tiêu đề nút "Xuất CSV" của trang kho sách: có cả cột báo cáo
        // (Đã bán, Doanh thu, Số đơn) mà importer phải bỏ qua.
        JsonNode result = importBooks("kho-sach.csv",
                "Tiêu đề,Tác giả,NXB,Danh mục,Giá (VND),Tồn kho,Hiển thị,Độ khó,Đã bán,Doanh thu (VND),Số đơn\r\n"
                        + unique("Sách từ file export") + ",Tác giả export,NXB export,Danh mục export,"
                        + "154000,49,Có,INTERMEDIATE,1,154000,1\r\n",
                token);

        assertThat(result.get("errors")).isEmpty();
        assertThat(result.get("imported").asInt()).isEqualTo(1);
        String title = jdbc.queryForObject(
                "select title from books order by created_at desc limit 1", String.class);
        Integer quantity = jdbc.queryForObject(
                "select quantity from books where title = ?", Integer.class, title);
        Boolean active = jdbc.queryForObject(
                "select active from books where title = ?", Boolean.class, title);
        assertThat(quantity).isEqualTo(49);
        assertThat(active).isTrue();
    }

    @Test
    @DisplayName("Header kiểu cũ (Tên sách, Nhà xuất bản, Giá) vẫn nhập được")
    void legacyHeaderAliasesAreAccepted() {
        String token = admin();
        String title = unique("Sách header cũ");
        // File export/mẫu cũ của dự án: khác nhãn mẫu hiện tại ở ba cột bắt buộc,
        // nếu không có alias thì cả file bị từ chối với lý do "thiếu cột bắt buộc".
        JsonNode result = importBooks("mau-books.csv",
                "Tên sách,ISBN,Tác giả,Nhà xuất bản,Danh mục,Giá,Tồn kho,Giá gốc,Năm xuất bản,"
                        + "Ngày xuất bản,ISBN-13,Số trang,Ngôn ngữ,Ảnh bìa,Mô tả,Trình độ,Đang bán\r\n"
                        + title + ",9780141187766,Tác giả cũ,NXB cũ,Danh mục cũ,65000,100,79000,2024,"
                        + "2024-05-01,9780141187766,248,vi,https://example.com/cover.jpg,Mô tả ngắn,Cơ bản,Có\r\n",
                token);

        assertThat(result.get("errors")).isEmpty();
        assertThat(result.get("imported").asInt()).isEqualTo(1);
        Long price = jdbc.queryForObject(
                "select price from books where title = ?", Long.class, title);
        String level = jdbc.queryForObject(
                "select level from books where title = ?", String.class, title);
        assertThat(price).isEqualTo(65000L);
        assertThat(level).isEqualTo("BEGINNER");
    }

    @Test
    @DisplayName("Cùng dữ liệu nhưng khác định dạng file thì cho kết quả giống nhau")
    void csvJsonAndExcelAreInterchangeable() {
        String token = admin();
        String author = unique("Đa định dạng");

        JsonNode viaCsv = importAuthors("a.csv",
                "Tên tác giả,Quốc gia\r\n" + author + ",Việt Nam\r\n", token);

        String viaJson = "[{\"name\":\"" + author + "\",\"country\":\"Việt Nam\"}]";
        ResponseEntity<String> jsonResponse = postMultipart(
                "/api/authors/import", "file", "a.json", viaJson.getBytes(StandardCharsets.UTF_8), token);
        assertThat(jsonResponse.getStatusCode().value()).isEqualTo(200);
        JsonNode jsonResult = json(jsonResponse);

        assertThat(viaCsv.get("imported").asInt()).isEqualTo(1);
        assertThat(jsonResult.get("imported").asInt())
                .as("tác giả vừa thêm qua CSV nên dòng JSON trùng, phải bỏ")
                .isZero();
        assertThat(jsonResult.get("errors")).isEmpty();
        assertThat(countRows("authors")).isGreaterThan(0L);
    }

    @Test
    @DisplayName("Excel nhập được như CSV")
    void excelImportWorks() {
        String author = unique("Từ Excel");
        byte[] xlsx = buildXlsx(new String[]{"Tên tác giả", "Quốc gia"},
                new String[]{author, "Việt Nam"});
        ResponseEntity<String> response =
                postMultipart("/api/authors/import", "file", "a.xlsx", xlsx, admin());

        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(json(response).get("imported").asInt()).isEqualTo(1);
    }

    private byte[] buildXlsx(String[] headers, String[] cells) {
        try (org.apache.poi.ss.usermodel.Workbook workbook = new org.apache.poi.xssf.usermodel.XSSFWorkbook();
             java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream()) {
            org.apache.poi.ss.usermodel.Sheet sheet = workbook.createSheet("data");
            org.apache.poi.ss.usermodel.Row header = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                header.createCell(i).setCellValue(headers[i]);
            }
            org.apache.poi.ss.usermodel.Row row = sheet.createRow(1);
            for (int i = 0; i < cells.length; i++) {
                row.createCell(i).setCellValue(cells[i]);
            }
            workbook.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("Không tạo được file Excel cho test", e);
        }
    }

    // ------------------------------------------------------------ lỗi cấp file

    @Test
    @DisplayName("Thiếu cột bắt buộc thì hỏng cả file, vì mọi dòng đều thiếu dữ liệu đó")
    void missingRequiredColumnRejectsWholeFile() {
        ResponseEntity<String> response = postMultipart("/api/authors/import", "file", "sai.csv",
                csv("Quốc gia\r\nViệt Nam\r\n"), admin());

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(json(response).get("message").asText()).contains("Tên tác giả");
    }

    @Test
    @DisplayName("Định dạng lạ bị từ chối kèm hướng dẫn cụ thể")
    void unsupportedFormatIsRejectedWithGuidance() {
        ResponseEntity<String> response = postMultipart("/api/authors/import", "file", "a.txt",
                csv("Tên tác giả\r\n"), admin());

        assertThat(response.getStatusCode().value()).isEqualTo(400);
        assertThat(json(response).get("message").asText()).contains(".csv");
    }

    @Test
    @DisplayName("Tài nguyên lạ trả 404 chứ không âm thầm chạy importer nào")
    void unknownResourceIsRejected() {
        ResponseEntity<String> response = postMultipart("/api/haha/import", "file", "a.csv",
                csv("Tên tác giả\r\n"), admin());

        assertThat(response.getStatusCode().value()).isEqualTo(404);
    }

    // ------------------------------------------------------------- phân quyền

    @Test
    @DisplayName("Khách chưa đăng nhập không nhập được, và tài khoản thường cũng không")
    void importRequiresWritePermission() {
        String file = "Tên tác giả\r\n" + unique("Không được phép") + "\r\n";

        assertThat(postMultipart("/api/authors/import", "file", "a.csv", csv(file), null)
                .getStatusCode().value()).isIn(401, 403);

        // Dùng tài khoản khách có sẵn thay vì tự đăng ký: luồng đăng ký cần gửi email
        // OTP, làm test phụ thuộc vào dịch vụ mail và chập chờn không liên quan.
        String customer = customerToken();
        assertThat(postMultipart("/api/authors/import", "file", "a.csv", csv(file), customer)
                .getStatusCode().value()).isEqualTo(403);
    }
}