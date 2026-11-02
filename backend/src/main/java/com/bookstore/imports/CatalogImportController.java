package com.bookstore.imports;

import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * Bốn endpoint nhập danh mục, dùng chung một luồng xử lý.
 *
 * <p>Khai báo bốn method riêng thay vì một method {@code /{resource}/import} có chủ
 * ý: nhật ký định vị theo đường dẫn cụ thể và {@code ApiOperationsTest} đối chiếu
 * đường dẫn khai báo với nhãn. Một mapping có biến sẽ bị chuẩn hoá thành
 * {@code /api/{id}/import}, không khớp nhãn {@code /api/books/import} nên log lúc
 * chạy thật cũng rơi vào nhãn dự phòng.
 *
 * <p>Đường dẫn nằm ngay dưới {@code /api/} để khớp sẵn quyền {@code book:write} /
 * {@code category:write} đã cấu hình trong {@code SecurityConfig}.
 */
@RestController
@RequestMapping("/api")
public class CatalogImportController {

    private final CatalogImportService importService;

    public CatalogImportController(CatalogImportService importService) {
        this.importService = importService;
    }

    /**
     * Nhập một loại tài nguyên.
     *
     * <p>Luôn trả 200 kể cả khi có dòng lỗi: lỗi nằm trong {@code errors} kèm số dòng
     * để admin sửa file. Chỉ khi hỏng cả file (sai định dạng, thiếu cột bắt buộc,
     * quá giới hạn dòng) mới trả 400.
     */
    @PostMapping(value = "/books/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ImportResultResponse importBooks(@RequestParam("file") MultipartFile file) {
        return importService.importFile("books", file);
    }

    @PostMapping(value = "/authors/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ImportResultResponse importAuthors(@RequestParam("file") MultipartFile file) {
        return importService.importFile("authors", file);
    }

    @PostMapping(value = "/publishers/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ImportResultResponse importPublishers(@RequestParam("file") MultipartFile file) {
        return importService.importFile("publishers", file);
    }

    @PostMapping(value = "/categories/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ImportResultResponse importCategories(@RequestParam("file") MultipartFile file) {
        return importService.importFile("categories", file);
    }
}