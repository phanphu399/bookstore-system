package com.bookstore.ai.conversation;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AiConversationRepository extends JpaRepository<AiConversation, UUID>, AiConversationRepositoryCustom {

    Optional<AiConversation> findByIdAndUserId(UUID id, UUID userId);

    List<AiConversation> findByUserId(UUID userId);

    Page<AiConversation> findByUserIdOrderByUpdatedAtDesc(UUID userId, Pageable pageable);

    Page<AiConversation> findAllByOrderByUpdatedAtDesc(Pageable pageable);

    long countByCreatedAtAfter(Instant after);

    @Query("select count(distinct c.userId) from AiConversation c")
    long countDistinctUsers();
}