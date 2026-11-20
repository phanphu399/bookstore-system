package com.bookstore.category;

import com.bookstore.audit.AuditActions;
import com.bookstore.audit.AuditService;
import com.bookstore.book.BookRepository;
import com.bookstore.category.dto.CategoryResponse;
import com.bookstore.category.dto.CategoryUpsertRequest;
import com.bookstore.common.exception.ConflictException;
import com.bookstore.common.exception.NotFoundException;
import com.bookstore.common.util.Slugs;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/** Danh mục (docs/07 §3): public đọc, admin ghi. */
@Service
public class CategoryService {

    private final CategoryRepository categoryRepository;
    private final BookRepository bookRepository;
    /** Nhật ký thao tác danh mục (V54) — chỉ ghi sau khi thao tác đã thành công. */
    private final AuditService auditService;

    public CategoryService(CategoryRepository categoryRepository, BookRepository bookRepository,
                           AuditService auditService) {
        this.categoryRepository = categoryRepository;
        this.bookRepository = bookRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> list() {
        return categoryRepository.findAllByOrderByNameAsc()
                .stream().map(CategoryResponse::from).toList();
    }

    @Transactional
    public CategoryResponse create(CategoryUpsertRequest request) {
        String name = request.name().trim();
        if (categoryRepository.existsByNameIgnoreCase(name)) {
            throw new ConflictException("Danh mục '" + name + "' đã tồn tại.");
        }
        Category category = new Category();
        category.setName(name);
        category.setSlug(uniqueSlug(Slugs.slugify(name)));
        category.setDescription(request.description());
        category.setParent(resolveParent(request.parentId()));
        CategoryResponse response = CategoryResponse.from(categoryRepository.save(category));
        // Ghi sau khi danh mục đã lưu, không ghi trước khi thành công.
        auditService.record(AuditActions.CATALOG_CREATED, AuditActions.RESOURCE_CATALOG,
                "Thêm danh mục: " + name, "categoryId=" + response.id());
        return response;
    }

    @Transactional
    public CategoryResponse update(UUID id, CategoryUpsertRequest request) {
        Category category = find(id);
        String name = request.name().trim();
        if (!category.getName().equalsIgnoreCase(name) && categoryRepository.existsByNameIgnoreCase(name)) {
            throw new ConflictException("Danh mục '" + name + "' đã tồn tại.");
        }
        category.setName(name);
        category.setDescription(request.description());
        Category parent = resolveParent(request.parentId());
        rejectCycle(category, parent);
        category.setParent(parent);
        CategoryResponse response = CategoryResponse.from(categoryRepository.save(category));
        auditService.record(AuditActions.CATALOG_UPDATED, AuditActions.RESOURCE_CATALOG,
                "Cập nhật danh mục: " + name, "categoryId=" + category.getId());
        return response;
    }

    @Transactional
    public void delete(UUID id) {
        Category category = find(id);
        // Chỉ tính sách chưa xoá: bản ghi xoá mềm cũ (nếu còn) sẽ được FK SET NULL
        // tự tách khi xoá danh mục, không chặn thao tác.
        if (bookRepository.existsByCategoryIdAndDeletedFalse(id)) {
            throw new ConflictException("Danh mục đang chứa sách, không thể xoá.");
        }
        // parent_id là NO ACTION nên nếu không kiểm tra, lỗi FK sẽ nổi ra dưới dạng
        // 409 chung chung. Nói rõ điều kiện để admin biết phải xử lý cây con trước.
        if (categoryRepository.existsByParentId(id)) {
            throw new ConflictException("Danh mục còn danh mục con, không thể xoá.");
        }
        categoryRepository.delete(category);
        // Tên đã nằm sẵn trong entity đã đọc, không cần truy vấn thêm để viết log.
        auditService.record(AuditActions.CATALOG_DELETED, AuditActions.RESOURCE_CATALOG,
                "Xoá danh mục: " + category.getName(), "categoryId=" + id);
    }

    private Category resolveParent(UUID parentId) {
        return parentId == null ? null : find(parentId);
    }

    /**
     * Chặn gán cha tạo vòng: A → B → C → A. Trước đây chỉ chặn "cha của chính nó",
     * nên admin vẫn đặt được A làm con của C (C là cháu của A) và cây danh mục
     * thành vòng — phía giao diện dựng cây bằng vòng lặp cha-con sẽ không dừng.
     *
     * Đi ngược từ cha được chọn lên gốc; nếu gặp chính danh mục đang sửa thì đã
     * tạo vòng. Dùng visited để chặn luôn trường hợp dữ liệu cũ đã có vòng sẵn.
     */
    private void rejectCycle(Category category, Category parent) {
        java.util.Set<UUID> visited = new java.util.HashSet<>();
        for (Category node = parent; node != null; node = node.getParent()) {
            if (node.getId().equals(category.getId())) {
                throw new ConflictException("Danh mục không thể là cha của chính nó hoặc của một danh mục cháu của nó.");
            }
            if (!visited.add(node.getId())) {
                break;
            }
        }
    }

    private Category find(UUID id) {
        return categoryRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Danh mục không tồn tại."));
    }

    private String uniqueSlug(String base) {
        String slug = base;
        int i = 1;
        while (categoryRepository.existsBySlug(slug)) {
            slug = base + "-" + (++i);
        }
        return slug;
    }
}