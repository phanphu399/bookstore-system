package com.bookstore.ai.conversation;

/** Loại hội thoại AI — khớp enum {@code ai_kind} trong PostgreSQL (docs/06 §3.10). */
public enum AiKind {
    ADVISOR,
    RAG,
    SEARCH,
    EXPLAIN
}
