package com.bookstore.search;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

public interface SearchLogRepository extends JpaRepository<SearchLog, UUID>,
        JpaSpecificationExecutor<SearchLog> {

    long countByCreatedAtGreaterThanEqual(Instant since);

    /**
     * Xoá lượt tìm cũ hơn mốc, mỗi lần chạy tối đa {@code batchSize} dòng và lấy dòng
     * cũ nhất trước để câu DELETE luôn nhẹ và không giữ lock toàn bảng.
     *
     * @return số dòng đã xoá
     */
    @Modifying
    @Transactional
    @Query(value = """
            DELETE FROM search_logs
            WHERE id IN (
                SELECT id FROM search_logs
                WHERE created_at < :cutoff
                ORDER BY created_at ASC
                LIMIT :batchSize
            )
            """, nativeQuery = true)
    int deleteCreatedBefore(@Param("cutoff") Instant cutoff, @Param("batchSize") int batchSize);
}