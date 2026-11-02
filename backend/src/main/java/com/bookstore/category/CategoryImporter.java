package com.bookstore.category;

import com.bookstore.category.dto.CategoryResponse;
import com.bookstore.category.dto.CategoryUpsertRequest;
import com.bookstore.common.exception.ConflictException;
import com.bookstore.imports.CatalogImporter;
import com.bookstore.imports.ImportCellParser;
import com.bookstore.imports.ImportColumn;
import com.bookstore.imports.ImportContext;
import com.bookstore.imports.ImportDataRow;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Nhập danh mục từ file.
 *
 * <p>Cột "Danh mục cha" xử lý thành hai đợt vì nó có thể trỏ tới một danh mục nằm
 * <i>sau</i> trong cùng file: đợt một tạo hết danh mục (chưa gán cha), đợt hai mới
 * gán. Gán cha ngay từng dòng sẽ khiến bất kỳ danh mục cha nào không nằm trước bị
 * coi là không tồn tại và cả dòng đó bị loại.
 *
 * <p>Việc chờ gán cha nằm trong {@link ImportContext#state}, sống theo request, nên
 * lần import sau không kế thừa gì từ lần trước.
 */
@Component
public class CategoryImporter implements CatalogImporter {

    private static final String SEEN = "category-name";
    private static final String PENDING_PARENTS = "pending-parents";

    private final CategoryService categoryService;
    private final CategoryRepository categoryRepository;
    private final ImportCellParser cells;

    public CategoryImporter(CategoryService categoryService, CategoryRepository categoryRepository,
                            ImportCellParser cells) {
        this.categoryService = categoryService;
        this.categoryRepository = categoryRepository;
        this.cells = cells;
    }

    @Override
    public String resource() {
        return "categories";
    }

    @Override
    public String displayName() {
        return "Danh mục";
    }

    @Override
    public List<ImportColumn> columns() {
        return List.of(
                ImportColumn.required("name", "Tên danh mục"),
                ImportColumn.optional("description", "Mô tả"),
                ImportColumn.optional("parentName", "Danh mục cha", "Cha", "Nhóm cha"));
    }

    @Override
    public boolean importRow(ImportDataRow row, ImportContext ctx) {
        String name = cells.text(row.get("name"));
        if (ImportCellParser.isBlank(name)) {
            ctx.error("name", "Tên danh mục không được để trống");
            return false;
        }
        name = name.trim();

        if (!ctx.seen(SEEN).add(name.toLowerCase(Locale.ROOT))) {
            ctx.error("name", "Trong file có nhiều dòng cùng tên \"" + name + "\"");
            return false;
        }
        if (categoryRepository.existsByNameIgnoreCase(name)) {
            return false;
        }

        String parentName = cells.text(row.get("parentName"));
        if (parentName != null && parentName.equalsIgnoreCase(name)) {
            ctx.error("parentName", "Danh mục không thể là cha của chính nó");
            return false;
        }

        CategoryUpsertRequest request = new CategoryUpsertRequest(
                name, cells.text(row.get("description")), null);
        cells.validateBean(request, ctx);
        if (ctx.hasRowErrors()) {
            return false;
        }

        CategoryResponse created;
        try {
            created = categoryService.create(request);
        } catch (ConflictException ex) {
            return false;
        }
        if (parentName != null) {
            Map<String, PendingParent> pending = ctx.state(PENDING_PARENTS);
            pending.put(created.id().toString(), new PendingParent(
                    created.name(), request.description(), parentName, ctx.currentRow()));
        }
        return true;
    }

    /** Đợt hai: gán danh mục cha sau khi mọi danh mục trong file đã tồn tại. */
    @Override
    public void finish(ImportContext ctx) {
        Map<String, PendingParent> pending = ctx.state(PENDING_PARENTS);
        if (pending.isEmpty()) {
            return;
        }
        // Danh mục cha có thể đã có sẵn trong DB lẫn do chính lần import này tạo, nên
        // tra một lần danh sách rồi so tên thay vì vài trăm truy vấn theo dòng.
        List<Category> all = categoryRepository.findAllByOrderByNameAsc();
        for (Map.Entry<String, PendingParent> entry : pending.entrySet()) {
            PendingParent waiting = entry.getValue();
            UUID childId = UUID.fromString(entry.getKey());
            Optional<Category> parent = all.stream()
                    .filter(candidate -> candidate.getName().equalsIgnoreCase(waiting.parentName()))
                    .findFirst();
            if (parent.isEmpty()) {
                ctx.errorAt(waiting.row(), "parentName", "Không tìm thấy danh mục cha \""
                        + waiting.parentName() + "\" cho danh mục \"" + waiting.childName() + "\"");
                continue;
            }
            if (parent.get().getId().equals(childId)) {
                ctx.errorAt(waiting.row(), "parentName", "Danh mục \"" + waiting.childName()
                        + "\" không thể là cha của chính nó");
                continue;
            }
            try {
                // Phải trả lại đúng mô tả đã nhập ở đợt một; để null sẽ xoá mất nó.
                categoryService.update(childId, new CategoryUpsertRequest(
                        waiting.childName(), waiting.description(), parent.get().getId()));
            } catch (RuntimeException ex) {
                ctx.errorAt(waiting.row(), "parentName", "Không gán được danh mục cha \""
                        + waiting.parentName() + "\" cho \"" + waiting.childName() + "\": " + ex.getMessage());
            }
        }
    }

    /**
     * @param description mô tả đã nhập ở đợt một, giữ lại để đợt hai ghi lại danh mục
     *                    mà không làm mất nó
     * @param row        dòng đã tạo danh mục này, để lỗi ở đợt hai trỏ đúng dòng
     */
    private record PendingParent(String childName, String description, String parentName, int row) {
    }
}