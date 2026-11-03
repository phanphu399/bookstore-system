package com.bookstore.ai.rag;

import com.bookstore.document.Document;
import com.bookstore.document.DocumentChunk;
import com.bookstore.document.DocumentChunkRepository;
import com.bookstore.document.DocumentKind;
import com.bookstore.document.DocumentRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Nạp tài liệu hệ thống/chính sách ({@link DocumentKind#SYSTEM_DOC}) vào ngữ cảnh trợ lý.
 *
 * <p>Khác mô tả sách, tài liệu hệ thống KHÔNG truy hồi theo vector: toàn bộ nội dung được
 * nạp nguyên văn cho mọi câu hỏi (advisor + RAG) để trợ lý luôn biết chính sách/quy định
 * của hệ thống. PostgreSQL là nguồn chuẩn; Qdrant không chứa tài liệu hệ thống.
 *
 * <p>Kết quả được cache ngắn (mặc định 20 giây) để không truy vấn DB mỗi lượt chat, nhưng
 * vẫn phản ánh thay đổi của admin gần như tức thì.
 */
@Service
public class SystemDocContextService {

    private static final Logger log = LoggerFactory.getLogger(SystemDocContextService.class);

    /** Giới hạn tổng độ dài ngữ cảnh tài liệu hệ thống nhồi vào prompt advisor (tránh phình token). */
    private static final int MAX_ADVISOR_CONTEXT_CHARS = 6000;

    private static final long CACHE_TTL_MS = 20_000L;

    private record Cached(long loadedAtMs, List<RagChunk> chunks, String advisorContext) {
    }

    private final DocumentRepository documentRepository;
    private final DocumentChunkRepository chunkRepository;

    private volatile Cached cache = new Cached(0L, List.of(), "");

    public SystemDocContextService(DocumentRepository documentRepository,
                                   DocumentChunkRepository chunkRepository) {
        this.documentRepository = documentRepository;
        this.chunkRepository = chunkRepository;
    }

    /** Chunk tài liệu hệ thống (bookId=null) để đưa vào ngữ cảnh RAG có trích dẫn. */
    public List<RagChunk> chunks() {
        return snapshot().chunks();
    }

    /** Ngữ cảnh tài liệu hệ thống dạng text gọn cho prompt advisor; rỗng nếu chưa có tài liệu. */
    public String advisorContext() {
        return snapshot().advisorContext();
    }

    private Cached snapshot() {
        Cached current = cache;
        long now = System.currentTimeMillis();
        if (now - current.loadedAtMs() < CACHE_TTL_MS) {
            return current;
        }
        Cached loaded = load();
        cache = loaded;
        return loaded;
    }

    private Cached load() {
        List<Document> documents = documentRepository.findByKindAndDeletedFalse(DocumentKind.SYSTEM_DOC);
        if (documents.isEmpty()) {
            return new Cached(System.currentTimeMillis(), List.of(), "");
        }
        Map<UUID, String> namesById = new HashMap<>();
        for (Document document : documents) {
            namesById.put(document.getId(), document.getOriginalName());
        }
        List<DocumentChunk> rows = chunkRepository.findSystemChunks();
        List<RagChunk> chunks = new ArrayList<>();
        StringBuilder context = new StringBuilder();
        String currentDocId = null;
        for (DocumentChunk row : rows) {
            String name = namesById.get(row.getDocumentId());
            if (name == null) {
                continue;
            }
            chunks.add(new RagChunk(row.getDocumentId(), null, name, null,
                    row.getPageNumber(), row.getChunkIndex(), row.getContent(), 1.0));
            if (!row.getDocumentId().toString().equals(currentDocId)) {
                appendLine(context, "\n[" + name + "]");
                currentDocId = row.getDocumentId().toString();
            }
            appendCapped(context, row.getContent());
        }
        String advisorContext = context.toString().strip();
        log.info("Nạp ngữ cảnh tài liệu hệ thống: documents={} chunks={} chars={}",
                documents.size(), chunks.size(), advisorContext.length());
        return new Cached(System.currentTimeMillis(), List.copyOf(chunks), advisorContext);
    }

    private static void appendLine(StringBuilder sb, String line) {
        if (sb.isEmpty()) {
            sb.append("TÀI LIỆU HỆ THỐNG/CHÍNH SÁCH (áp dụng khi câu hỏi liên quan):");
        }
        sb.append(line).append('\n');
    }

    private static void appendCapped(StringBuilder sb, String content) {
        if (content == null || content.isBlank()) {
            return;
        }
        if (sb.length() >= MAX_ADVISOR_CONTEXT_CHARS) {
            return;
        }
        int room = MAX_ADVISOR_CONTEXT_CHARS - sb.length();
        String text = content.strip();
        sb.append(text.length() <= room ? text : text.substring(0, Math.max(room, 0))).append('\n');
    }
}
