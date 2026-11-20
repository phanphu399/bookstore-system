package com.bookstore.audit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;

import java.io.File;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Bắt buộc mọi API phải có thao tác hiển thị được trong nhật ký.
 * <p>
 * Test quét toàn bộ {@code @RestController} rồi đối chiếu từng mapping với
 * {@link ApiOperations}. Thêm endpoint mà quên khai báo sẽ đỏ ở đây, không phải
 * để admin phát hiện sau khi lên production.
 */
class ApiOperationsTest {

    /** Các mapping không ghi vào nhật ký: endpoint kỹ thuật/side-effect-free. */
    private static final List<String> IGNORED = List.of();

    @Test
    @DisplayName("Mọi endpoint đều có nhãn thao tác và câu tiếng Việt đọc được")
    void everyEndpointHasAnOperationLabel() throws Exception {
        List<String> missing = new ArrayList<>();

        for (Class<?> controller : controllers()) {
            String base = firstMapping(
                    AnnotatedElementUtils.findMergedAnnotation(controller, RequestMapping.class));
            for (Method method : controller.getDeclaredMethods()) {
                RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(
                        method, RequestMapping.class);
                if (mapping == null) {
                    continue;
                }
                for (RequestMethod verb : mapping.method()) {
                    for (String path : pathsOf(mapping)) {
                        // Chuẩn hoá về đúng dạng khai báo: {bookId} -> {id}, bỏ / cuối.
                        String pattern = ApiOperations.normalise(join(base, path));
                        if (IGNORED.contains(pattern)) {
                            continue;
                        }
                        if (!ApiOperations.hasExplicitLabel(verb.name(), pattern)) {
                            missing.add(verb + " " + pattern + "  (" + controller.getSimpleName()
                                    + "#" + method.getName() + ")");
                        }
                    }
                }
            }
        }

        assertThat(missing)
                .as("Thiếu nhãn thao tác trong ApiOperations cho các endpoint sau. "
                        + "Thêm vào ApiOperations.java để nhật ký hiện đúng việc đã làm.")
                .isEmpty();
    }

    @Test
    @DisplayName("Nhãn không rỗng, không trùng mã kỹ thuật và viết hoa đầu câu")
    void labelsAreReadable() {
        List<String> bad = new ArrayList<>();
        ApiOperations.all().forEach((key, label) -> {
            if (label == null || label.isBlank()) {
                bad.add(key + " -> rong");
                return;
            }
            if (label.matches("(?i)^[A-Z]+ /.*")) {
                bad.add(key + " -> " + label + " (con la duong dan ky thuat)");
            }
            if (!Character.isUpperCase(label.charAt(0))) {
                bad.add(key + " -> " + label + " (chua viet hoa dau cau)");
            }
        });
        assertThat(bad).as("Nhan chua dung chuan").isEmpty();
    }

    @Test
    @DisplayName("Thao tác quan trọng được ghi đúng tên, không rơi về nhãn chung")
    void keyOperationsAreNamed() {
        String id = "6f1c2d3a-1111-2222-3333-444455556666";
        String voucherId = "7a2b3c4d-5555-6666-7777-888899990000";

        assertThat(ApiOperations.explicitLabel("POST", "/api/orders/" + id + "/cancel"))
                .isEqualTo("Huỷ đơn hàng của tôi");
        assertThat(ApiOperations.explicitLabel("POST", "/api/users/" + id + "/lock"))
                .isEqualTo("Khoá tài khoản");
        assertThat(ApiOperations.explicitLabel("POST", "/api/vouchers/" + voucherId + "/claim"))
                .isEqualTo("Nhận voucher");
        assertThat(ApiOperations.explicitLabel("DELETE", "/api/cart/items/" + id))
                .isEqualTo("Xoá sách khỏi giỏ hàng");
        assertThat(ApiOperations.explicitLabel("PATCH", "/api/books/" + id + "/reindex"))
                .isEqualTo("Đánh index lại một cuốn sách");
        assertThat(ApiOperations.explicitLabel("DELETE", "/api/admin/email-templates/" + id))
                .isEqualTo("Khôi phục mẫu email về mặc định");
    }

    @Test
    @DisplayName("Đường dẫn thật khớp với mẫu khai báo dù có uuid, query và dấu gạch")
    void normaliseMakesRealPathsMatchPatterns() {
        assertThat(ApiOperations.normalise("/api/orders/6f1c2d3a-1111-2222-3333-444455556666/cancel?x=1"))
                .isEqualTo("/api/orders/{id}/cancel");
        assertThat(ApiOperations.normalise("/api/books/{bookId}/reviews/"))
                .isEqualTo("/api/books/{id}/reviews");
        assertThat(ApiOperations.explicitLabel("POST",
                "/api/books/6f1c2d3a-1111-2222-3333-444455556666/reviews"))
                .isEqualTo("Viết đánh giá sách");
    }

    @Test
    @DisplayName("Endpoint chưa khai báo vẫn có câu mô tả, không để trống")
    void undeclaredEndpointStillReadable() {
        String label = AuditDescription.label("SHOP", AuditActions.REQUEST, "GET",
                "/api/mot-tinh-nang-moi/abc");
        assertThat(label).isNotBlank();
        assertThat(label).as("không nên để lộ mã kỹ thuật").isNotEqualToIgnoringCase(AuditActions.REQUEST);
    }

    /**
     * Quét thư mục class đã biên dịch để lấy mọi {@code @RestController}. Dùng JDK thuần
     * để không phải thêm thư viện quét classpath chỉ vì một test.
     */
    private static List<Class<?>> controllers() throws Exception {
        Path root = Path.of(ApiOperations.class.getProtectionDomain()
                .getCodeSource().getLocation().toURI());
        assertThat(Files.isDirectory(root))
                .as("Khong thay thu muc class da bien dich tai %s", root)
                .isTrue();

        ClassLoader loader = ApiOperationsTest.class.getClassLoader();
        List<Class<?>> found = new ArrayList<>();
        try (Stream<Path> paths = Files.walk(root)) {
            List<Path> classFiles = paths
                    .filter(p -> p.toString().endsWith("Controller.class"))
                    .sorted()
                    .toList();
            for (Path classFile : classFiles) {
                String relative = root.relativize(classFile).toString();
                String name = relative.substring(0, relative.length() - ".class".length())
                        .replace(File.separatorChar, '.').replace('/', '.');
                Class<?> type = Class.forName(name, false, loader);
                if (type.isAnnotationPresent(RestController.class)) {
                    found.add(type);
                }
            }
        }
        assertThat(found).as("Khong tim thay controller nao de kiem tra do phu nhan thao tac")
                .isNotEmpty();
        return found;
    }

    /**
     * {@code @RequestMapping("/x")} và {@code @PostMapping("/x")} đều ghi vào thuộc
     * tính {@code value}; {@code path} là bí danh của nó nên có thể rỗng.
     */
    private static List<String> pathsOf(RequestMapping mapping) {
        List<String> paths = new ArrayList<>(List.of(mapping.path()));
        paths.addAll(List.of(mapping.value()));
        return paths.stream().filter(p -> p != null && !p.isBlank()).distinct().toList();
    }

    private static String firstMapping(RequestMapping mapping) {
        if (mapping == null) {
            return "";
        }
        List<String> paths = pathsOf(mapping);
        return paths.isEmpty() ? "" : paths.get(0);
    }

    private static String join(String base, String path) {
        String prefix = base == null ? "" : base.trim();
        String suffix = path == null ? "" : path.trim();
        String combined = prefix + (suffix.isEmpty() ? "" : suffix);
        combined = combined.replaceAll("/{2,}", "/");
        if (!combined.startsWith("/")) {
            combined = "/" + combined;
        }
        if (combined.length() > 1 && combined.endsWith("/")) {
            combined = combined.substring(0, combined.length() - 1);
        }
        return combined.toLowerCase(Locale.ROOT);
    }
}
