package com.bookstore.document;

import com.bookstore.ai.metrics.RagMetrics;
import com.bookstore.common.domain.SyncStatus;
import com.bookstore.config.DocumentProperties;
import com.bookstore.document.chunking.ChunkingService;
import com.bookstore.document.extraction.DocumentTextExtractor;
import com.bookstore.embedding.EmbeddingService;
import com.bookstore.vector.DocumentVectorStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Nhánh re-embed khi mất tệp PDF gốc (đĩa ephemeral bị xoá sau deploy): phải nhúng lại
 * vector từ chunk có sẵn trong PostgreSQL, và KHÔNG xoá chunk khi lỗi.
 */
@ExtendWith(MockitoExtension.class)
class DocumentIndexingServiceTest {

    @Mock
    private DocumentRepository documentRepository;
    @Mock
    private DocumentChunkRepository chunkRepository;
    @Mock
    private DocumentChunkWriter chunkWriter;
    @Mock
    private DocumentStorageService storageService;
    @Mock
    private DocumentTextExtractor textExtractor;
    @Mock
    private ChunkingService chunkingService;
    @Mock
    private EmbeddingService embeddingService;
    @Mock
    private RagMetrics metrics;
    @Mock
    private DocumentVectorStore vectorStore;

    private DocumentIndexingService service;

    @BeforeEach
    void setUp() {
        DocumentProperties properties =
                new DocumentProperties("./data/documents", 20L * 1024 * 1024, 40, "fs", "", "", "documents");
        service = new DocumentIndexingService(documentRepository, chunkRepository, chunkWriter, storageService,
                textExtractor, chunkingService, embeddingService, properties, metrics, provider());
    }

    @SuppressWarnings("unchecked")
    private ObjectProvider<DocumentVectorStore> provider() {
        ObjectProvider<DocumentVectorStore> provider = org.mockito.Mockito.mock(ObjectProvider.class);
        // lenient: nhánh re-embed lỗi sớm (chưa gọi Qdrant) sẽ không dùng tới store.
        org.mockito.Mockito.lenient().when(provider.getIfAvailable()).thenReturn(vectorStore);
        return provider;
    }

    private Document document(int embeddingVersion) {
        Document document = new Document();
        document.setId(UUID.randomUUID());
        document.setBookId(UUID.randomUUID());
        document.setOriginalName("tai-lieu.pdf");
        document.setPageCount(6);
        document.setChunkCount(2);
        document.setEmbeddingVersion(embeddingVersion);
        document.setSyncStatus(SyncStatus.PENDING);
        return document;
    }

    private DocumentChunk chunk(int index, String content) {
        DocumentChunk chunk = new DocumentChunk();
        chunk.setDocumentId(UUID.randomUUID());
        chunk.setChunkIndex(index);
        chunk.setPageNumber(index + 1);
        chunk.setCharCount(content.length());
        chunk.setContent(content);
        return chunk;
    }

    @Test
    @DisplayName("mất file gốc: nhúng lại vector từ chunk có sẵn, tăng embeddingVersion")
    void reEmbedTuChunkKhiMatFileGoc() {
        Document document = document(2);
        when(documentRepository.findById(document.getId())).thenReturn(Optional.of(document));
        when(storageService.exists(document.getId() + ".pdf")).thenReturn(false);
        when(chunkRepository.findByDocumentIdOrderByChunkIndexAsc(document.getId()))
                .thenReturn(List.of(chunk(0, "chunk mot"), chunk(1, "chunk hai")));
        when(embeddingService.embedBatch(anyList())).thenReturn(List.of(new float[]{0.1f}, new float[]{0.2f}));

        service.indexDocument(document.getId());

        verify(storageService, never()).read(anyString());
        verify(textExtractor, never()).extract(any(), any(), any());
        verify(vectorStore).deleteByDocumentId(document.getId());
        ArgumentCaptor<List<DocumentChunk>> chunks = ArgumentCaptor.forClass(List.class);
        verify(vectorStore).upsertChunks(org.mockito.ArgumentMatchers.eq(document),
                org.mockito.ArgumentMatchers.eq(3), chunks.capture(), anyList());
        assertThat(chunks.getValue()).hasSize(2);
        assertThat(document.getSyncStatus()).isEqualTo(SyncStatus.COMPLETED);
        assertThat(document.getEmbeddingVersion()).isEqualTo(3);
        assertThat(document.getChunkCount()).isEqualTo(2);
        assertThat(document.getPageCount()).isEqualTo(6);
        assertThat(document.getLastIndexedAt()).isNotNull();
        verify(metrics).recordIngestSuccess(anyLong());
    }

    @Test
    @DisplayName("mất file gốc và không còn chunk: báo lỗi để admin upload lại, không dọn chunk")
    void matFileGocKhongConChunk() {
        Document document = document(2);
        when(documentRepository.findById(document.getId())).thenReturn(Optional.of(document));
        when(storageService.exists(document.getId() + ".pdf")).thenReturn(false);
        when(chunkRepository.findByDocumentIdOrderByChunkIndexAsc(document.getId())).thenReturn(List.of());

        assertThatThrownBy(() -> service.indexDocument(document.getId()))
                .isInstanceOf(DocumentProcessingException.class)
                .hasMessageContaining("upload lại");

        verify(chunkWriter, never()).replaceChunks(any(), anyList());
        verify(vectorStore, never()).upsertChunks(any(), anyInt(), anyList(), anyList());
        assertThat(document.getSyncStatus()).isEqualTo(SyncStatus.FAILED);
        verify(metrics).recordIngestFailed(anyLong());
    }

    @Test
    @DisplayName("lỗi khi re-embed: giữ nguyên chunk, chỉ đánh FAILED")
    void loiReEmbedKhongXoaChunk() {
        Document document = document(2);
        when(documentRepository.findById(document.getId())).thenReturn(Optional.of(document));
        when(storageService.exists(document.getId() + ".pdf")).thenReturn(false);
        when(chunkRepository.findByDocumentIdOrderByChunkIndexAsc(document.getId()))
                .thenReturn(List.of(chunk(0, "chunk mot")));
        when(embeddingService.embedBatch(anyList())).thenThrow(new IllegalStateException("OpenAI lỗi"));

        assertThatThrownBy(() -> service.indexDocument(document.getId()))
                .isInstanceOf(DocumentProcessingException.class)
                .hasMessageContaining("Re-embed tài liệu thất bại");

        verify(chunkWriter, never()).replaceChunks(any(), anyList());
        assertThat(document.getSyncStatus()).isEqualTo(SyncStatus.FAILED);
        assertThat(document.getErrorMessage()).contains("OpenAI lỗi");
    }

    @Test
    @DisplayName("còn file gốc: trích xuất PDF như cũ, thay toàn bộ chunk")
    void conFileGocThiTrichXuatChuan() {
        Document document = document(1);
        document.setPageCount(null);
        when(documentRepository.findById(document.getId())).thenReturn(Optional.of(document));
        when(storageService.exists(document.getId() + ".pdf")).thenReturn(true);
        when(storageService.read(document.getId() + ".pdf")).thenReturn("%PDF-1.7 bytes".getBytes());
        when(textExtractor.extract(any(), any(), any())).thenReturn(
                new com.bookstore.document.extraction.ExtractedText(1, List.of(
                        "Trang mot chua day du van ban tieng Viet de trich xut va chia thanh chunk")));
        when(chunkingService.chunk(any())).thenReturn(List.of(
                new com.bookstore.document.chunking.TextChunk(1, "noi dung chunk")));
        when(embeddingService.embedBatch(anyList())).thenReturn(List.of(new float[]{0.3f}));

        service.indexDocument(document.getId());

        verify(chunkWriter).replaceChunks(org.mockito.ArgumentMatchers.eq(document.getId()), anyList());
        verify(storageService).read(document.getId() + ".pdf");
        verify(vectorStore).upsertChunks(org.mockito.ArgumentMatchers.eq(document),
                org.mockito.ArgumentMatchers.eq(2), anyList(), anyList());
        assertThat(document.getPageCount()).isEqualTo(1);
        assertThat(document.getLastIndexedAt()).isAfter(Instant.now().minusSeconds(30));
        verify(chunkRepository, never()).findByDocumentIdOrderByChunkIndexAsc(any());
    }

    @Test
    @DisplayName("tài liệu đã xoá: chỉ dọn vector, không đọc file")
    void taiLieuDaXoa() {
        UUID documentId = UUID.randomUUID();
        Document document = document(1);
        document.setDeleted(true);
        when(documentRepository.findById(documentId)).thenReturn(Optional.of(document));

        service.indexDocument(documentId);

        verify(vectorStore).deleteByDocumentId(documentId);
        verify(storageService, never()).exists(anyString());
        verify(storageService, never()).read(anyString());
        verify(metrics, never()).recordIngestSuccess(anyLong());
    }

    @Test
    @DisplayName("PDF không trích xuất được chữ: đánh FAILED và dọn chunk")
    void pdfKhongCoChu() {
        Document document = document(1);
        when(documentRepository.findById(document.getId())).thenReturn(Optional.of(document));
        when(storageService.exists(document.getId() + ".pdf")).thenReturn(true);
        when(storageService.read(document.getId() + ".pdf")).thenReturn("pdf".getBytes());
        when(textExtractor.extract(any(), any(), any())).thenReturn(
                new com.bookstore.document.extraction.ExtractedText(1, List.of("   ")));
        when(chunkingService.chunk(any())).thenReturn(List.of());

        assertThatThrownBy(() -> service.indexDocument(document.getId()))
                .isInstanceOf(DocumentProcessingException.class);

        assertThat(document.getSyncStatus()).isEqualTo(SyncStatus.FAILED);
        verify(chunkWriter).replaceChunks(document.getId(), List.of());
        verify(metrics).recordIngestFailed(anyLong());
        verify(vectorStore, never()).upsertChunks(any(), anyInt(), anyList(), anyList());
    }
}
