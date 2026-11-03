package com.bookstore.document.chunking;

/** Chunk văn bản sau khi chia (docs/09-rag-design.md §2.5). */
public record TextChunk(int pageNumber, String content) {
}