package com.bookstore.ai.conversation;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/** Fragment tùy biến cho {@link AiConversationRepository} (tìm kiếm động bằng Criteria API). */
public interface AiConversationRepositoryCustom {

    /**
     * Tìm kiếm hội thoại cho admin: lọc theo loại (ADVISOR/RAG/...) và từ khoá khớp tiêu đề
     * hoặc email người dùng. Tham số null/rỗng thì bỏ qua bộ lọc tương ứng.
     */
    Page<AiConversation> adminSearch(AiKind kind, String keyword, Pageable pageable);
}
