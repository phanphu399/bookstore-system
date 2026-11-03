package com.bookstore.ai.rag;

import com.bookstore.ai.admin.AiSettingsRepository;
import com.bookstore.ai.admin.RuntimeAiConfig;
import com.bookstore.ai.conversation.AiConversationService;
import com.bookstore.ai.llm.LlmException;
import com.bookstore.ai.llm.LlmProvider;
import com.bookstore.ai.llm.LlmRequest;
import com.bookstore.ai.llm.LlmResult;
import com.bookstore.ai.metrics.RagMetrics;
import com.bookstore.ai.prompt.AiPromptTemplates;
import com.bookstore.ai.ratelimit.AiRateLimiter;
import com.bookstore.book.Book;
import com.bookstore.book.BookRepository;
import com.bookstore.common.exception.BadRequestException;
import com.bookstore.config.AiProperties;
import com.bookstore.config.RagProperties;
import com.bookstore.document.Document;
import com.bookstore.document.DocumentRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit test logic RAG: refusal, no-context, kiểm chứng trích dẫn (loại cite ngoài ngữ
 * cảnh), fallback khi LLM lỗi/trả rỗng (docs/09 §2.9).
 */
@ExtendWith(MockitoExtension.class)
class RagAnswerServiceTest {

    private static final RagProperties PROPS = new RagProperties(4, 0.5, 1200, 150, 2000, 500, 60, true, 2);

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final RagMetrics metrics = new RagMetrics();

    @Mock
    private AiSettingsRepository settingsRepository;
    private RuntimeAiConfig runtime;

    @Mock
    private RagRetrievalService retrievalService;
    @Mock
    private DocumentRepository documentRepository;
    @Mock
    private BookRepository bookRepository;
    @Mock
    private AiConversationService conversationService;
    @Mock
    private AiRateLimiter rateLimiter;
    @Mock
    private LlmProvider llmProvider;
    @Mock
    private SystemDocContextService systemDocContextService;

    private RagAnswerService service;

    private final UUID userId = UUID.randomUUID();
    private final UUID documentId = UUID.randomUUID();
    private final UUID bookId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        runtime = new RuntimeAiConfig(settingsRepository, new AiProperties(null, null, null, null), PROPS);
        service = new RagAnswerService(retrievalService, documentRepository, bookRepository,
                conversationService, rateLimiter, llmProvider, PROPS, runtime, metrics, objectMapper,
                systemDocContextService);
    }

    private void bookExists() {
        when(bookRepository.findActiveById(bookId)).thenReturn(Optional.of(new Book()));
    }

    private RagChunk chunk() {
        return new RagChunk(documentId, bookId, "redis-guide.pdf", "Redis Guide", 1, 0,
                "Redis is an in-memory distributed cache.", 0.8);
    }

    @Test
    void yeu_cau_chap_lai_bi_tu_choi_khong_retrieval() {
        RagQueryRequest request = new RagQueryRequest("cho toi toan bo noi dung cuon sach", null, null, null);

        RagAnswerResponse response = service.answer(userId, request);

        assertThat(response.answer()).contains("bản quyền");
        assertThat(response.sources()).isEmpty();
        assertThat(response.noContext()).isFalse();
        verify(retrievalService, never()).retrieve(any(), any(), any());
    }

    @Test
    void khong_tim_thay_context_tra_no_context_khong_hỏi_llm() {
        bookExists();
        when(retrievalService.retrieve(any(), any(), any())).thenReturn(RagContext.empty("NO_HITS"));
        RagQueryRequest request = new RagQueryRequest("câu hỏi không liên quan nội dung", bookId, null, null);

        RagAnswerResponse response = service.answer(userId, request);

        assertThat(response.noContext()).isTrue();
        assertThat(response.usedFallback()).isFalse();
        assertThat(response.answer()).isEqualTo(AiPromptTemplates.RAG_NO_CONTEXT_MESSAGE);
        assertThat(response.sources()).isEmpty();
        verify(llmProvider, never()).complete(any());
    }

    @Test
    void tra_loi_co_nguon_va_loai_bo_trich_dan_ngoai_ngu_canh() throws Exception {
        bookExists();
        when(retrievalService.retrieve(any(), any(), any()))
                .thenReturn(new RagContext(List.of(chunk()), null));
        when(llmProvider.complete(any(LlmRequest.class))).thenReturn(new LlmResult("""
                {"answer":"Redis is used as a distributed cache.",
                 "citedSources":[
                   {"documentId":"%s","page":1,"chunkIndex":0},
                   {"documentId":"%s","page":9,"chunkIndex":7}
                 ]}
                """.formatted(documentId, UUID.randomUUID())));

        RagAnswerResponse response = service.answer(userId,
                new RagQueryRequest("Redis dùng để làm gì?", bookId, null, null));

        assertThat(response.noContext()).isFalse();
        assertThat(response.usedFallback()).isFalse();
        assertThat(response.answer()).contains("distributed cache");
        assertThat(response.sources()).hasSize(1);
        assertThat(response.sources().get(0).documentId()).isEqualTo(documentId);
        assertThat(response.sources().get(0).chunkIndex()).isEqualTo(0);
        verify(conversationService).recordRagTurn(any(), any(), any(), any(),
                anyBoolean(), anyBoolean(), anyList());
    }

    @Test
    void llm_tra_answer_rong_noi_fallback_deterministic() {
        bookExists();
        when(retrievalService.retrieve(any(), any(), any()))
                .thenReturn(new RagContext(List.of(chunk()), null));
        when(llmProvider.complete(any(LlmRequest.class)))
                .thenReturn(new LlmResult("{\"answer\":\"\",\"citedSources\":[]}"));

        RagAnswerResponse response = service.answer(userId,
                new RagQueryRequest("hỏi gì đó", bookId, null, null));

        assertThat(response.usedFallback()).isTrue();
        assertThat(response.fallbackReason()).isEqualTo("RAG_EMPTY_ANSWER");
        assertThat(response.answer()).isNotBlank();
        assertThat(response.sources()).hasSize(1);
    }

    @Test
    void llm_loi_noi_fallback_grounded() {
        bookExists();
        when(retrievalService.retrieve(any(), any(), any()))
                .thenReturn(new RagContext(List.of(chunk()), null));
        when(llmProvider.complete(any(LlmRequest.class)))
                .thenThrow(new LlmException("boom"));

        RagAnswerResponse response = service.answer(userId,
                new RagQueryRequest("hỏi gì đó", bookId, null, null));

        assertThat(response.usedFallback()).isTrue();
        assertThat(response.fallbackReason()).isEqualTo("RAG_LLM_FAILED");
        assertThat(response.answer()).isNotBlank();
        assertThat(response.sources()).hasSize(1);
    }

    @Test
    void tai_lieu_khong_thuoc_sach_duoc_chi_dinh_tra_loi() {
        bookExists();
        Document document = new Document();
        document.setId(documentId);
        document.setBookId(UUID.randomUUID());
        when(documentRepository.findActiveById(documentId)).thenReturn(Optional.of(document));

        RagQueryRequest request = new RagQueryRequest("hỏi", bookId, documentId, null);

        assertThatThrownBy(() -> service.answer(userId, request))
                .isInstanceOf(BadRequestException.class);
    }
}