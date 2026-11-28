package com.bookstore.book;

import com.bookstore.author.Author;
import com.bookstore.author.AuthorRepository;
import com.bookstore.author.AuthorService;
import com.bookstore.author.dto.AuthorUpsertRequest;
import com.bookstore.book.dto.BookUpsertRequest;
import com.bookstore.category.Category;
import com.bookstore.category.CategoryRepository;
import com.bookstore.category.CategoryService;
import com.bookstore.category.dto.CategoryResponse;
import com.bookstore.category.dto.CategoryUpsertRequest;
import com.bookstore.common.exception.ConflictException;
import com.bookstore.imports.CatalogImporter;
import com.bookstore.imports.ImportCellParser;
import com.bookstore.imports.ImportColumn;
import com.bookstore.imports.ImportContext;
import com.bookstore.imports.ImportDataRow;
import com.bookstore.publisher.Publisher;
import com.bookstore.publisher.PublisherRepository;
import com.bookstore.publisher.PublisherService;
import com.bookstore.publisher.dto.PublisherResponse;
import com.bookstore.publisher.dto.PublisherUpsertRequest;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

/**
 * Nhập sách từ file.
 *
 * <p>Sách là dòng phức tạp nhất vì tham chiếu tác giả / NXB / danh mục bằng <i>tên</i>
 * chứ không phải id. Theo yêu cầu, tên chưa có sẽ được tự tạo — nhưng chỉ tạo khi
 * dòng đó vốn hợp lệ, để file nhập sai không sinh thêm tác giả rác.
 *
 * <p>Tra cứu tên được ghi đệm trong {@link ImportContext#state}: một file 2.000 sách
 * cùng tác giả sẽ chỉ hỏi DB một lần thay vì 2.000 lần.
 */
@Component
public class BookImporter implements CatalogImporter {

    private static final String SEEN_ISBN = "book-isbn";
    private static final String SEEN_TITLE = "book-title";
    private static final String AUTHORS = "author-by-name";
    private static final String PUBLISHERS = "publisher-by-name";
    private static final String CATEGORIES = "category-by-name";

    private final BookService bookService;
    private final BookRepository bookRepository;
    private final AuthorService authorService;
    private final AuthorRepository authorRepository;
    private final PublisherService publisherService;
    private final PublisherRepository publisherRepository;
    private final CategoryService categoryService;
    private final CategoryRepository categoryRepository;
    private final ImportCellParser cells;

    public BookImporter(BookService bookService, BookRepository bookRepository,
                        AuthorService authorService, AuthorRepository authorRepository,
                        PublisherService publisherService, PublisherRepository publisherRepository,
                        CategoryService categoryService, CategoryRepository categoryRepository,
                        ImportCellParser cells) {
        this.bookService = bookService;
        this.bookRepository = bookRepository;
        this.authorService = authorService;
        this.authorRepository = authorRepository;
        this.publisherService = publisherService;
        this.publisherRepository = publisherRepository;
        this.categoryService = categoryService;
        this.categoryRepository = categoryRepository;
        this.cells = cells;
    }

    @Override
    public String resource() {
        return "books";
    }

    @Override
    public String displayName() {
        return "Sách";
    }

    /**
     * Cột nhận khi import sách.
     *
     * <p>Alias ghi kèm vì dữ liệu thật của admin hay đặt tiêu đề khác: file export
     * cũ dùng "Tên sách"/"Nhà xuất bản"/"Giá", mẫu của hệ thống cũ dùng "Giá bán",
     * "Ảnh bìa", "Trình độ", "Đang bán". Thiếu alias thì cả file bị từ chối ở cấp
     * file với thông báo "thiếu cột bắt buộc" dù dữ liệu hợp lệ.
     */
    @Override
    public List<ImportColumn> columns() {
        return List.of(
                ImportColumn.required("title", "Tiêu đề", "Tên sách"),
                ImportColumn.required("authorName", "Tác giả", "Tên tác giả"),
                ImportColumn.required("publisherName", "NXB", "Nhà xuất bản"),
                ImportColumn.required("categoryName", "Danh mục", "Tên danh mục"),
                ImportColumn.optional("isbn", "ISBN", "ISBN-13"),
                ImportColumn.required("price", "Giá (VND)", "Giá", "Giá bán", "Đơn giá"),
                ImportColumn.required("quantity", "Tồn kho", "Số lượng"),
                ImportColumn.optional("publicationYear", "Năm xuất bản", "Năm XB"),
                ImportColumn.optional("description", "Mô tả", "Tóm tắt"),
                ImportColumn.optional("imageUrl", "Ảnh", "Ảnh bìa", "URL ảnh"),
                ImportColumn.optional("topics", "Chủ đề"),
                ImportColumn.optional("level", "Độ khó", "Trình độ", "Cấp độ"),
                ImportColumn.optional("ageRange", "Lứa tuổi", "Độ tuổi"),
                ImportColumn.optional("active", "Hiển thị", "Đang bán", "Trạng thái"));
    }

    @Override
    public boolean importRow(ImportDataRow row, ImportContext ctx) {
        String title = cells.text(row.get("title"));
        if (ImportCellParser.isBlank(title)) {
            ctx.error("title", "Tiêu đề không được để trống");
            return false;
        }
        title = title.trim();

        if (!ctx.seen(SEEN_TITLE).add(title.toLowerCase(Locale.ROOT))) {
            ctx.error("title", "Trong file có nhiều dòng cùng tiêu đề \"" + title + "\"");
            return false;
        }

        String isbn = ImportCellParser.normalizeIsbn(row.get("isbn"));
        if (isbn != null) {
            if (!ctx.seen(SEEN_ISBN).add(isbn)) {
                ctx.error("isbn", "Trong file có nhiều dòng cùng ISBN " + isbn);
                return false;
            }
            if (bookRepository.isbnExistsAny(isbn)) {
                // Sách đã có sẵn ISBN này: bỏ qua như dòng trùng, không phải lỗi.
                return false;
            }
        }

        // Đọc hết giá trị rồi mới đối chiếu, để một dòng thiếu 3 ô vẫn báo đủ 3 lỗi
        // thay vì chỉ lỗi đầu tiên rồi bỏ dòng.
        BigDecimal price = cells.money(row.get("price"), "price", "Giá (VND)", ctx);
        Integer quantity = cells.nonNegativeInt(row.get("quantity"), "quantity", "Tồn kho", ctx);
        Integer publicationYear = cells.year(row.get("publicationYear"), "publicationYear", "Năm xuất bản", ctx);
        BookLevel level = parseLevel(row.get("level"), ctx);
        Boolean active = parseActive(row.get("active"), ctx);
        String description = cells.text(row.get("description"));
        String imageUrl = cells.text(row.get("imageUrl"));
        String ageRange = cells.text(row.get("ageRange"));
        List<String> topics = cells.list(row.get("topics"));

        // Kiểm tra phần dữ liệu của chính dòng sách TRƯỚC khi tìm/tạo tác giả, NXB,
        // danh mục: một dòng hỏng không nên để lại tác giả rác trong DB. Ba id quan
        // hệ để null ở bước này được — chúng không có ràng buộc @NotNull, và giá trị
        // thật sẽ được Bean Validation kiểm lại ở lúc tạo sách.
        cells.validateBean(new BookUpsertRequest(
                title, isbn, description, imageUrl, null, price, quantity, publicationYear,
                null, null, null, level, ageRange, topics, null, null, null, active, null), ctx);
        if (ctx.hasRowErrors()) {
            return false;
        }

        UUID authorId = resolveAuthor(row.get("authorName"), ctx);
        UUID publisherId = resolvePublisher(row.get("publisherName"), ctx);
        UUID categoryId = resolveCategory(row.get("categoryName"), ctx);
        if (ctx.hasRowErrors()) {
            return false;
        }

        BookUpsertRequest request = new BookUpsertRequest(
                title, isbn, description, imageUrl, null, price, quantity, publicationYear,
                authorId, publisherId, categoryId, level, ageRange, topics,
                null, null, null, active, null);

        try {
            bookService.create(request);
            return true;
        } catch (ConflictException ex) {
            // Hai lần import chạy song song cùng thêm một ISBN: coi như trùng.
            return false;
        }
    }

    // ---- tra cứu / tự tạo quan hệ -------------------------------------------------

    private UUID resolveAuthor(String rawName, ImportContext ctx) {
        String name = cells.text(rawName);
        if (name == null) {
            ctx.error("authorName", "Tác giả không được để trống");
            return null;
        }
        Map<String, UUID> cache = ctx.state(AUTHORS);
        UUID cached = cache.get(key(name));
        if (cached != null) {
            return cached;
        }
        Optional<Author> existing = findAuthor(name);
        if (existing.isPresent()) {
            cache.put(key(name), existing.get().getId());
            return existing.get().getId();
        }
        AuthorUpsertRequest request = new AuthorUpsertRequest(name, null, null, null, null, null, null);
        UUID created = authorService.create(request).id();
        cache.put(key(name), created);
        ctx.note("Đã tự tạo tác giả: " + name);
        return created;
    }

    private Optional<Author> findAuthor(String name) {
        Optional<Author> exact = authorRepository.findByName(name);
        if (exact.isPresent()) {
            return exact;
        }
        // findByName là so khớp phân biệt hoa thường theo collation của DB, nên
        // dùng "Tô" trong khi DB lưu "tô" vẫn phải ra kết quả đúng.
        return authorRepository.findAllByNameContainingIgnoreCase(name,
                        org.springframework.data.domain.PageRequest.of(0, 5))
                .stream()
                .filter(candidate -> candidate.getName().equalsIgnoreCase(name))
                .findFirst();
    }

    private UUID resolvePublisher(String rawName, ImportContext ctx) {
        String name = cells.text(rawName);
        if (name == null) {
            ctx.error("publisherName", "NXB không được để trống");
            return null;
        }
        Map<String, UUID> cache = ctx.state(PUBLISHERS);
        UUID cached = cache.get(key(name));
        if (cached != null) {
            return cached;
        }
        Optional<Publisher> exact = publisherRepository.findByName(name);
        Optional<Publisher> existing = exact.isPresent() ? exact
                : publisherRepository.findAllByNameContainingIgnoreCase(name,
                                org.springframework.data.domain.PageRequest.of(0, 5))
                        .stream()
                        .filter(candidate -> candidate.getName().equalsIgnoreCase(name))
                        .findFirst();
        if (existing.isPresent()) {
            cache.put(key(name), existing.get().getId());
            return existing.get().getId();
        }
        PublisherResponse created = publisherService.create(new PublisherUpsertRequest(
                name, null, null, null, null, null, null, null, null));
        cache.put(key(name), created.id());
        ctx.note("Đã tự tạo NXB: " + name);
        return created.id();
    }

    private UUID resolveCategory(String rawName, ImportContext ctx) {
        String name = cells.text(rawName);
        if (name == null) {
            ctx.error("categoryName", "Danh mục không được để trống");
            return null;
        }
        Map<String, UUID> cache = ctx.state(CATEGORIES);
        UUID cached = cache.get(key(name));
        if (cached != null) {
            return cached;
        }
        List<CategoryResponse> all = categories(ctx);
        Optional<CategoryResponse> existing = all.stream()
                .filter(candidate -> candidate.name().equalsIgnoreCase(name))
                .findFirst();
        if (existing.isPresent()) {
            cache.put(key(name), existing.get().id());
            return existing.get().id();
        }
        CategoryResponse created = categoryService.create(new CategoryUpsertRequest(name, null, null));
        all.add(created);
        cache.put(key(name), created.id());
        ctx.note("Đã tự tạo danh mục: " + name);
        return created.id();
    }

    /**
     * Danh mục ít nên tải một lần cho cả lần import thay vì tra mỗi dòng.
     *
     * <p>Bọc {@code new ArrayList} vì danh sách trả về từ repository là bất biến,
     * còn dòng sách sau có thể cần thêm danh mục mới tạo ở chính lần import này.
     */
    @SuppressWarnings("unchecked")
    private List<CategoryResponse> categories(ImportContext ctx) {
        Map<String, Object> state = ctx.state(CATEGORIES + "-all");
        return (List<CategoryResponse>) state.computeIfAbsent("list",
                key -> new java.util.ArrayList<>(categoryRepository.findAllByOrderByNameAsc().stream()
                        .map(com.bookstore.category.dto.CategoryResponse::from)
                        .toList()));
    }

    // ---- diễn giải giá trị enum / boolean ----------------------------------------

    /** Độ khó nhập bằng tiếng Việt lẫn tên enum; ô trống thì để null (mặc định của DB). */
    private BookLevel parseLevel(String raw, ImportContext ctx) {
        String value = cells.text(raw);
        if (value == null) {
            return null;
        }
        return switch (key(value)) {
            case "co ban", "beginner", "de" -> BookLevel.BEGINNER;
            case "trung cap", "intermediate", "trungcap" -> BookLevel.INTERMEDIATE;
            case "nang", "advanced", "kho" -> BookLevel.ADVANCED;
            case "tat ca", "all levels", "alllevels", "moi cap" -> BookLevel.ALL_LEVELS;
            default -> {
                ctx.error("level", "Độ khó không hợp lệ: \"" + value
                        + "\". Chọn: Cơ bản, Trung cấp, Nâng cao hoặc Tất cả");
                yield null;
            }
        };
    }

    /** Ô "Hiển thị" hiểu cả có/không, 1/0, true/false, đang bán/ẩn. */
    private Boolean parseActive(String raw, ImportContext ctx) {
        String value = cells.text(raw);
        if (value == null) {
            return null;
        }
        return switch (key(value)) {
            case "co", "true", "1", "yes", "y", "dang ban", "con ban", "hien thi" -> Boolean.TRUE;
            case "khong", "false", "0", "no", "n", "an", "dang an", "khong hien thi" -> Boolean.FALSE;
            default -> {
                ctx.error("active", "Giá trị \"Hiển thị\" không hợp lệ: \"" + value
                        + "\". Chọn Có/Không (hoặc Đang bán/Đang ẩn) hoặc 1/0");
                yield null;
            }
        };
    }

    /**
     * Khoá so khớp tên: bỏ dấu và hạ chữ thường để "Cơ bản" khớp "co ban", và để
     * "Nguyễn Du" không tạo tách riêng với "Nguyen Du" trong cùng một lần nhập.
     */
    private static String key(String name) {
        return ImportCellParser.normalizeHeader(name);
    }
}