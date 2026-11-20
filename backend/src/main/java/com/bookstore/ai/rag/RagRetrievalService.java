package com.bookstore.ai.rag;

import com.bookstore.ai.admin.RuntimeAiConfig;
import com.bookstore.book.Book;
import com.bookstore.book.BookRepository;
import com.bookstore.config.RagProperties;
import com.bookstore.document.Document;
import com.bookstore.document.DocumentChunk;
import com.bookstore.document.DocumentChunkRepository;
import com.bookstore.document.DocumentRepository;
import com.bookstore.embedding.EmbeddingService;
import com.bookstore.vector.DocumentVectorStore;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;

/**
 * Truy xuất ngữ cảnh RAG (docs/09 §2.7): embed câu hỏi → tìm vector trên Qdrant
 * {@code document_embeddings} → hydrate nội dung chunk + tên sách/tài liệu từ PostgreSQL.
 *
 * <p>Mọi hit từ Qdrant đều được đối chiếu lại với PG: hit nào hết chunk (vector mồ côi)
 * sẽ bị bỏ — payload Qdrant không bao giờ là nguồn dữ liệu.
 */
@Service
public class RagRetrievalService {

    private static final Logger log = LoggerFactory.getLogger(RagRetrievalService.class);

    /** Từ khoá vô nghĩa tiếng Việt/Anh bỏ qua khi trích từ khoá cho hybrid search. */
    private static final Set<String> STOPWORDS = Set.of(
            "cua", "va", "la", "the", "cho", "cac", "ve", "trong", "vu", "bang", "theo",
            "nhung", "khong", "duoc", "lam", "sao", "nhu", "nao", "cach", "gi", "ai",
            "con", "mot", "may", "nay", "do", "nhieu", "it", "ra", "len", "xuong",
            "with", "and", "for", "how", "what", "which", "about", "that", "this",
            "da", "dang", "se", "co", "khi", "neu", "tra", "loi", "thong", "tin",
            "cau", "hoi", "document", "doc", "pdf", "file", "vector", "colletion");

    private final EmbeddingService embeddingService;
    private final ObjectProvider<DocumentVectorStore> vectorStoreProvider;
    private final DocumentChunkRepository chunkRepository;
    private final DocumentRepository documentRepository;
    private final BookRepository bookRepository;
    private final RagProperties properties;
    private final RuntimeAiConfig runtime;

    /**
     * Pool embed giới hạn để avoid serialize toàn bộ request trên một thread như cũ: tối đa
     * {@code EMBED_THREADS} luồng chạy song song, hàng đợi hữu hạn; khi quá tải thì từ chối
     * (fail-fast) thay vì chờ vô hạn rồi timeout ở {@link #embedWithTimeout}.
     */
    private static final int EMBED_THREADS = 4;
    private static final int EMBED_QUEUE_CAPACITY = 16;
    private static final int KEYWORD_LIMIT = 200;
    /** Giữ chỗ các từ khoá không dùng đến để tránh NUL byte làm PostgreSQL lỗi "invalid byte sequence". */
    private static final String NO_TERM_PATTERN = "%__NO_TERM_9f8e7d__%";

    private final ThreadPoolExecutor embedExecutor = new ThreadPoolExecutor(
            EMBED_THREADS, EMBED_THREADS, 0L, TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(EMBED_QUEUE_CAPACITY),
            runnable -> {
                Thread thread = new Thread(runnable, "ai-rag-embed");
                thread.setDaemon(true);
                return thread;
            },
            new ThreadPoolExecutor.AbortPolicy());

    public RagRetrievalService(EmbeddingService embeddingService,
                               ObjectProvider<DocumentVectorStore> vectorStoreProvider,
                               DocumentChunkRepository chunkRepository,
                               DocumentRepository documentRepository,
                               BookRepository bookRepository,
                               RagProperties properties,
                               RuntimeAiConfig runtime) {
        this.embeddingService = embeddingService;
        this.vectorStoreProvider = vectorStoreProvider;
        this.chunkRepository = chunkRepository;
        this.documentRepository = documentRepository;
        this.bookRepository = bookRepository;
        this.properties = properties;
        this.runtime = runtime;
    }

    public RagContext retrieve(String question, UUID bookId, UUID documentId) {
        RagContext vectorContext = retrieveByVector(question, bookId, documentId);
        if (!vectorContext.isEmpty() || !properties.hybridEnabled()) {
            return vectorContext;
        }
        List<RagChunk> keywordChunks = keywordSearch(question, bookId, documentId);
        if (keywordChunks.isEmpty()) {
            return vectorContext;
        }
        log.info("RAG retrieval: fallback từ khoá (n={}) vì vector không đủ, reason={}",
                keywordChunks.size(), vectorContext.fallbackReason());
        return new RagContext(keywordChunks, "KEYWORD_FALLBACK");
    }

    /** Tìm vector trên Qdrant; nếu ngưỡng quá cao và không ra kết quả thì nới lỏng ngưỡng một lần. */
    private RagContext retrieveByVector(String question, UUID bookId, UUID documentId) {
        DocumentVectorStore store = vectorStoreProvider.getIfAvailable();
        if (store == null) {
            log.warn("RAG retrieval: Qdrant đang tắt (qdrant.enabled=false).");
            return RagContext.empty("VECTOR_STORE_DISABLED");
        }
        float[] vector;
        try {
            vector = embedWithTimeout(question);
        } catch (Exception ex) {
            log.warn("RAG retrieval: embed câu hỏi lỗi: {}", ex.getMessage());
            return RagContext.empty("EMBEDDING_FAILED");
        }
        List<DocumentVectorStore.Hit> hits = searchWithThreshold(store, vector, bookId, documentId,
                runtime.effectiveRagScoreThreshold());
        if (hits == null) {
            return RagContext.empty("RETRIEVAL_FAILED");
        }
        if (hits.isEmpty()) {
            double threshold = runtime.effectiveRagScoreThreshold();
            if (threshold > 0) {
                double relaxed = Math.max(0.1, threshold * 0.6);
                hits = searchWithThreshold(store, vector, bookId, documentId, relaxed);
                if (hits == null) {
                    return RagContext.empty("RETRIEVAL_FAILED");
                }
            }
        }
        if (hits.isEmpty()) {
            return RagContext.empty("NO_HITS");
        }
        List<RagChunk> chunks = hydrate(hits);
        if (chunks.isEmpty()) {
            return RagContext.empty("STALE_HITS");
        }
        return new RagContext(chunks, null);
    }

    private List<DocumentVectorStore.Hit> searchWithThreshold(DocumentVectorStore store, float[] vector,
                                                              UUID bookId, UUID documentId, double threshold) {
        try {
            return store.searchChunks(vector, runtime.effectiveRagTopK(), threshold, bookId, documentId);
        } catch (Exception ex) {
            log.warn("RAG retrieval: tìm vector lỗi (threshold={}): {}", threshold, ex.getMessage());
            return null;
        }
    }

    /** Tìm chunk theo từ khoá (hybrid): rút từ khoá từ câu, khớp nội dung PG rồi xếp theo số từ khớp. */
    private List<RagChunk> keywordSearch(String question, UUID bookId, UUID documentId) {
        List<String> terms = extractTerms(question);
        if (terms.isEmpty()) {
            log.debug("RAG retrieval: không rút được từ khoá nào từ câu hỏi.");
            return List.of();
        }
        String[] patterns = new String[5];
        Arrays.fill(patterns, NO_TERM_PATTERN);
        for (int i = 0; i < Math.min(terms.size(), patterns.length); i++) {
            patterns[i] = "%" + escapeLike(terms.get(i)) + "%";
        }
        List<DocumentChunk> rows = chunkRepository.keywordSearch(bookId, documentId,
                patterns[0], patterns[1], patterns[2], patterns[3], patterns[4],
                PageRequest.of(0, KEYWORD_LIMIT));
        if (rows.isEmpty()) {
            return List.of();
        }
        // Truy vấn chung (không giới hạn sách/tài liệu): loại chunk tài liệu hệ thống
        // (bookId=null) để không trùng với ngữ cảnh do SystemDocContextService luôn nạp.
        boolean generalQuery = bookId == null && documentId == null;
        rows = rows.stream().filter(row -> !generalQuery || row.getBookId() != null).toList();
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<UUID, String> documentNames = loadDocumentNames(rows.stream()
                .map(DocumentChunk::getDocumentId).collect(Collectors.toSet()));
        Map<UUID, String> bookTitles = loadBookTitles(rows.stream()
                .map(DocumentChunk::getBookId).collect(Collectors.toSet()));

        List<RagChunk> matched = new ArrayList<>(rows.size());
        for (DocumentChunk row : rows) {
            int matchedTerms = countMatchedTerms(row.getContent(), terms);
            if (matchedTerms <= 0) {
                continue;
            }
            double score = Math.min(1.0, 0.5 + 0.1 * matchedTerms);
            matched.add(new RagChunk(row.getDocumentId(), row.getBookId(),
                    documentNames.get(row.getDocumentId()), bookTitles.get(row.getBookId()),
                    row.getPageNumber(), row.getChunkIndex(), row.getContent(), score));
        }
        matched.sort(Comparator.comparingDouble(RagChunk::score).reversed());
        int topK = runtime.effectiveRagTopK();
        if (matched.size() > topK) {
            return matched.subList(0, topK);
        }
        return matched;
    }

    private List<String> extractTerms(String question) {
        String normalized = question == null ? "" : question.toLowerCase(Locale.ROOT);
        String[] words = normalized.split("[^\\p{L}\\p{Nd}]+");
        List<String> terms = new ArrayList<>();
        for (String word : words) {
            if (word.length() < 3 || STOPWORDS.contains(word)) {
                continue;
            }
            if (!terms.contains(word)) {
                terms.add(word);
            }
        }
        return terms;
    }

    private int countMatchedTerms(String content, List<String> terms) {
        if (content == null) {
            return 0;
        }
        String lower = content.toLowerCase(Locale.ROOT);
        int count = 0;
        for (String term : terms) {
            if (lower.contains(term)) {
                count++;
            }
        }
        return count;
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private float[] embedWithTimeout(String text) {
        Future<float[]> future;
        try {
            future = embedExecutor.submit(() -> embeddingService.embedOne(text));
        } catch (RejectedExecutionException ex) {
            throw new RagRetrievalException("Hệ thống trả lời đang quá tải, vui lòng thử lại sau.");
        }
        try {
            return future.get(properties.embeddingTimeoutSeconds(), TimeUnit.SECONDS);
        } catch (TimeoutException ex) {
            future.cancel(true);
            throw new RagRetrievalException("Nhúng câu hỏi vượt quá thời gian cho phép.");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new RagRetrievalException("Nhúng câu hỏi bị ngắt.");
        } catch (ExecutionException ex) {
            if (ex.getCause() instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw new RagRetrievalException("Nhúng câu hỏi thất bại: " + ex.getCause().getMessage(), ex.getCause());
        }
    }

    /** Đối chiếu hit Qdrant → chunk trong PG, và bổ sung tên sách/tài liệu cho trích dẫn. */
    private List<RagChunk> hydrate(List<DocumentVectorStore.Hit> hits) {
        // Gom chunkIndex theo document để query một lần (không N+1).
        Map<UUID, List<Integer>> indexesByDocument = new HashMap<>();
        for (DocumentVectorStore.Hit hit : hits) {
            indexesByDocument.computeIfAbsent(hit.documentId(), k -> new ArrayList<>()).add(hit.chunkIndex());
        }
        Map<UUID, Map<Integer, String>> contentByDocument = new HashMap<>();
        for (Map.Entry<UUID, List<Integer>> entry : indexesByDocument.entrySet()) {
            Map<Integer, String> map = new HashMap<>();
            for (DocumentChunk chunk : chunkRepository.findByDocumentIdAndChunkIndexIn(entry.getKey(), entry.getValue())) {
                map.put(chunk.getChunkIndex(), chunk.getContent());
            }
            contentByDocument.put(entry.getKey(), map);
        }

        Map<UUID, String> documentNames = loadDocumentNames(hits.stream()
                .map(DocumentVectorStore.Hit::documentId).collect(Collectors.toSet()));
        Map<UUID, String> bookTitles = loadBookTitles(hits.stream()
                .map(DocumentVectorStore.Hit::bookId).collect(Collectors.toSet()));

        List<RagChunk> chunks = new ArrayList<>(hits.size());
        for (DocumentVectorStore.Hit hit : hits) {
            String content = contentByDocument.getOrDefault(hit.documentId(), Map.of()).get(hit.chunkIndex());
            if (content == null) {
                log.debug("Bỏ hit mồ côi (chunk không còn trong PG): document={} chunk={}",
                        hit.documentId(), hit.chunkIndex());
                continue;
            }
            chunks.add(new RagChunk(
                    hit.documentId(),
                    hit.bookId(),
                    documentNames.get(hit.documentId()),
                    bookTitles.get(hit.bookId()),
                    hit.page(),
                    hit.chunkIndex(),
                    content,
                    hit.score()));
        }
        return chunks;
    }

    private Map<UUID, String> loadDocumentNames(Set<UUID> documentIds) {
        Map<UUID, String> names = new HashMap<>();
        for (Document document : documentRepository.findAllById(documentIds)) {
            names.put(document.getId(), document.getOriginalName());
        }
        return names;
    }

    private Map<UUID, String> loadBookTitles(Set<UUID> bookIds) {
        Map<UUID, String> titles = new HashMap<>();
        Set<UUID> ids = bookIds.stream().filter(java.util.Objects::nonNull).collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return titles;
        }
        for (Book book : bookRepository.findAllById(ids)) {
            titles.put(book.getId(), book.getTitle());
        }
        return titles;
    }

    @PreDestroy
    void shutdown() {
        embedExecutor.shutdownNow();
    }
}