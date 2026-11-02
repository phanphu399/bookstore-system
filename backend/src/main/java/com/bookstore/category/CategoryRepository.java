package com.bookstore.category;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CategoryRepository extends JpaRepository<Category, UUID> {

    Optional<Category> findBySlug(String slug);

    boolean existsBySlug(String slug);

    boolean existsByNameIgnoreCase(String name);

    /** Có danh mục con nào đang trỏ tới danh mục này không — chặn xoá khi còn cây con. */
    boolean existsByParentId(UUID parentId);

    List<Category> findAllByOrderByNameAsc();

    /**
     * Toàn bộ id trong cây con của danh mục gốc (kể cả chính nó) — lọc sách theo danh mục
     * cha phải hiện sách của các danh mục con. CategoryService đã chặn tạo vòng tham chiếu
     * (chọn cha không được nằm trong chính cây con) nên đệ quy an toàn.
     */
    @Query(nativeQuery = true, value = """
            WITH RECURSIVE subtree AS (
                SELECT id FROM categories WHERE id = :rootId
                UNION ALL
                SELECT c.id FROM categories c
                JOIN subtree s ON c.parent_id = s.id
            )
            SELECT id FROM subtree
            """)
    List<UUID> findSubtreeIds(@Param("rootId") UUID rootId);
}