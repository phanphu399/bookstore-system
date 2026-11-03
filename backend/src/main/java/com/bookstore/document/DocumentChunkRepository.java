package com.bookstore.document;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface DocumentChunkRepository extends JpaRepository<DocumentChunk, UUID> {

    List<DocumentChunk> findByDocumentIdOrderByChunkIndexAsc(UUID documentId);

    /** Nạp chunk theo (document, danh sách index) để hydrate từ kết quả Qdrant. */
    @Query("select c from DocumentChunk c "
            + "where c.documentId = :documentId and c.chunkIndex in :indexes order by c.chunkIndex")
    List<DocumentChunk> findByDocumentIdAndChunkIndexIn(@Param("documentId") UUID documentId,
                                                        @Param("indexes") Collection<Integer> indexes);

    /** Toàn bộ chunk của tài liệu hệ thống ({@code book_id is null}) để nạp vào ngữ cảnh trợ lý. */
    @Query("select c from DocumentChunk c where c.bookId is null order by c.documentId, c.chunkIndex")
    List<DocumentChunk> findSystemChunks();

    /** Bulk delete trực tiếp (không qua entity remove) để xoá chunk cũ TRƯỚC khi insert mới cùng (document, index). */
    @Modifying
    @Query("delete from DocumentChunk c where c.documentId = :documentId")
    void deleteByDocumentId(@Param("documentId") UUID documentId);

    long countByDocumentId(UUID documentId);

    /**
     * Tìm chunk theo từ khoá (hybrid fallback khi vector không ra kết quả). Khớp không phân
     * biệt hoa thường trên chunk ta thấy dấu; giới hạn tối đa 5 từ khoá có ý nghĩa, mỗi
     * chunk chỉ cần khớp ít nhất một từ. Điểm tương đồng được tính ở tầng service (số từ khớp).
     * {@code pageable} giới hạn số dòng trả về để tránh truy vấn không giới hạn.
     */
    @Query("""
            select c from DocumentChunk c
            where (:bookId is null or c.bookId = :bookId)
              and (:documentId is null or c.documentId = :documentId)
              and (c.content ilike :term1
                or c.content ilike :term2
                or c.content ilike :term3
                or c.content ilike :term4
                or c.content ilike :term5)
            order by c.documentId, c.chunkIndex
            """)
    List<DocumentChunk> keywordSearch(@Param("bookId") UUID bookId,
                                      @Param("documentId") UUID documentId,
                                      @Param("term1") String term1,
                                      @Param("term2") String term2,
                                      @Param("term3") String term3,
                                      @Param("term4") String term4,
                                      @Param("term5") String term5,
                                      Pageable pageable);
}
