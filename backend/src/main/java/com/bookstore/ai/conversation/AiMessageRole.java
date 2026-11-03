package com.bookstore.ai.conversation;

/** Vai trò message trong hội thoại — khớp CHECK constraint của {@code ai_messages}. */
public enum AiMessageRole {
    SYSTEM,
    USER,
    ASSISTANT,
    TOOL
}
