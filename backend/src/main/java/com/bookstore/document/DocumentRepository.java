package com.bookstore.document;

import com.bookstore.common.domain.SyncStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DocumentRepository extends JpaRepository<Document, UUID> {

    @Query("select d from Document d where d.id = :id and d.deleted = false")
    Optional<Document> findActiveById(@Param("id") UUID id);

    Page<Document> findByDeletedFalseOrderByCreatedAtDesc(Pageable pageable);

    List<Document> findByKindAndDeletedFalse(DocumentKind kind);

    @Query("select d from Document d where d.kind = :kind and d.deleted = false"
            + " order by d.createdAt desc")
    Page<Document> findByKindAndDeletedFalseOrderByCreatedAtDesc(@Param("kind") DocumentKind kind,
                                                                Pageable pageable);

    @Query("select d from Document d where d.kind = :kind and d.bookId = :bookId and d.deleted = false")
    Optional<Document> findByKindAndBookIdAndDeletedFalse(@Param("kind") DocumentKind kind,
                                                          @Param("bookId") UUID bookId);

    @Query("select count(d) > 0 from Document d where d.id = :id and d.deleted = false")
    boolean existsActiveById(@Param("id") UUID id);

    long countBySyncStatusAndDeletedFalse(SyncStatus status);
}