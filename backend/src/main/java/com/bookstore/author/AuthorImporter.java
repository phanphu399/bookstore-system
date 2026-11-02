package com.bookstore.author;

import com.bookstore.author.dto.AuthorUpsertRequest;
import com.bookstore.common.exception.ConflictException;
import com.bookstore.imports.CatalogImporter;
import com.bookstore.imports.ImportCellParser;
import com.bookstore.imports.ImportColumn;
import com.bookstore.imports.ImportContext;
import com.bookstore.imports.ImportDataRow;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Nhập tác giả từ file.
 *
 * <p>Cột bám theo đúng tiêu đề nút "Xuất CSV" sẵn có ở trang quản lý tác giả, để
 * admin xuất ra rồi điền ngược lại được ngay mà không phải đối chiếu tên cột.
 */
@Component
public class AuthorImporter implements CatalogImporter {

    /** Khoá trùng tên trong chính file, tách khỏi DB để không sót sang lần import sau. */
    private static final String SEEN = "author-name";

    private final AuthorService authorService;
    private final AuthorRepository authorRepository;
    private final ImportCellParser cells;

    public AuthorImporter(AuthorService authorService, AuthorRepository authorRepository,
                          ImportCellParser cells) {
        this.authorService = authorService;
        this.authorRepository = authorRepository;
        this.cells = cells;
    }

    @Override
    public String resource() {
        return "authors";
    }

    @Override
    public String displayName() {
        return "Tác giả";
    }

    @Override
    public List<ImportColumn> columns() {
        return List.of(
                ImportColumn.required("name", "Tên tác giả"),
                ImportColumn.optional("country", "Quốc gia"),
                ImportColumn.optional("birthYear", "Năm sinh"),
                ImportColumn.optional("deathYear", "Năm mất"),
                ImportColumn.optional("website", "Website"),
                ImportColumn.optional("bio", "Tiểu sử"),
                ImportColumn.optional("photoUrl", "Ảnh", "Ảnh tác giả", "Avatar"));
    }

    @Override
    public boolean importRow(ImportDataRow row, ImportContext ctx) {
        String name = cells.text(row.get("name"));
        if (ImportCellParser.isBlank(name)) {
            ctx.error("name", "Tên tác giả không được để trống");
            return false;
        }
        name = name.trim();

        // Trùng trong chính file bị báo như lỗi dòng để admin sửa file, còn trùng với
        // dữ liệu đang có thì bỏ qua im lặng — đó là chuyện thường, không phải lỗi.
        String dedupeKey = name.toLowerCase(java.util.Locale.ROOT);
        if (!ctx.seen(SEEN).add(dedupeKey)) {
            ctx.error("name", "Trong file có nhiều dòng cùng tên \"" + name + "\"");
            return false;
        }
        if (authorRepository.existsByNameIgnoreCase(name)) {
            return false;
        }

        AuthorUpsertRequest request = new AuthorUpsertRequest(
                name,
                cells.text(row.get("bio")),
                cells.text(row.get("country")),
                cells.historicalYear(row.get("birthYear"), "birthYear", "Năm sinh", ctx),
                cells.historicalYear(row.get("deathYear"), "deathYear", "Năm mất", ctx),
                cells.text(row.get("photoUrl")),
                cells.text(row.get("website")));

        // Đối chiếu luật của AuthorUpsertRequest để lỗi (năm mất trước năm sinh, quá
        // 255 ký tự...) có đúng câu chữ như khi admin nhập tay, kèm số dòng file.
        cells.validateBean(request, ctx);
        if (ctx.hasRowErrors()) {
            return false;
        }

        try {
            authorService.create(request);
            return true;
        } catch (ConflictException ex) {
            // Hai request song song cùng thêm một tên: coi như trùng, bỏ qua.
            return false;
        }
    }
}