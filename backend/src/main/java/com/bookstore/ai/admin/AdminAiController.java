package com.bookstore.ai.admin;

import com.bookstore.ai.conversation.AiConversationRepository;
import com.bookstore.ai.conversation.AiMessageRepository;
import com.bookstore.ai.llm.LlmProvider;
import com.bookstore.ai.metrics.RagMetrics;
import com.bookstore.common.domain.SyncStatus;
import com.bookstore.document.DocumentChunkRepository;
import com.bookstore.document.DocumentRepository;
import com.bookstore.vector.DocumentVectorStore;
import com.bookstore.vector.JobStatus;
import com.bookstore.vector.VectorSyncJobRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Quản trị AI (Admin AI): tổng quan observability, hội thoại + feedback, cấu hình runtime
 * (LLM/RAG/rate-limit/prompt), thống kê vector và chạy đánh giá RAG.
 *
 * <p>Bảo mật: nằm dưới {@code /api/admin/**} → yêu cầu quyền {@code dashboard:view}.
 */
@RestController
@RequestMapping("/api/admin/ai")
@Tag(name = "Admin AI", description = "Quản trị AI: cấu hình runtime, hội thoại, vector, đánh giá")
public class AdminAiController {

    private final RagMetrics ragMetrics;
    private final AiConversationRepository conversationRepository;
    private final AiMessageRepository messageRepository;
    private final DocumentRepository documentRepository;
    private final DocumentChunkRepository chunkRepository;
    private final VectorSyncJobRepository vectorSyncJobRepository;
    private final RuntimeAiConfig runtime;
    private final LlmProvider llmProvider;
    private final AdminAiEvalService evalService;
    private final ObjectProvider<DocumentVectorStore> documentVectorStoreProvider;

    public AdminAiController(RagMetrics ragMetrics,
                             AiConversationRepository conversationRepository,
                             AiMessageRepository messageRepository,
                             DocumentRepository documentRepository,
                             DocumentChunkRepository chunkRepository,
                             VectorSyncJobRepository vectorSyncJobRepository,
                             RuntimeAiConfig runtime,
                             LlmProvider llmProvider,
                             AdminAiEvalService evalService,
                             ObjectProvider<DocumentVectorStore> documentVectorStoreProvider) {
        this.ragMetrics = ragMetrics;
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.documentRepository = documentRepository;
        this.chunkRepository = chunkRepository;
        this.vectorSyncJobRepository = vectorSyncJobRepository;
        this.runtime = runtime;
        this.llmProvider = llmProvider;
        this.evalService = evalService;
        this.documentVectorStoreProvider = documentVectorStoreProvider;
    }

    @Operation(summary = "Tổng quan AI: metric, hội thoại, config, tài liệu, vector")
    @GetMapping("/overview")
    public AiOverviewResponse overview() {
        Instant since = Instant.now().minus(24, ChronoUnit.HOURS);
        ConversationStats conversations = new ConversationStats(
                conversationRepository.count(),
                conversationRepository.countDistinctUsers(),
                conversationRepository.countByCreatedAtAfter(since),
                messageRepository.countByFeedback("LIKE"),
                messageRepository.countByFeedback("DISLIKE"),
                messageRepository.countByCreatedAtAfter(since));

        LlmInfo llm = new LlmInfo(llmProvider.provider(), runtime.effectiveModel(),
                runtime.effectiveTemperature(), runtime.effectiveMaxTokens(), runtime.effectiveTimeoutMs());

        ConfigSummary config = new ConfigSummary(
                runtime.effectiveCandidateTopK(), runtime.effectiveMaxRecommendations(),
                runtime.effectiveRagTopK(), runtime.effectiveRagScoreThreshold(),
                runtime.effectiveRateLimitEnabled(), runtime.effectivePerUserPerHour(),
                runtime.effectiveAdminPerHour());

        return new AiOverviewResponse(ragMetrics.snapshot(), conversations, llm, config,
                documentStats(), vectorStats());
    }

    @Operation(summary = "Danh sách cấu hình AI hiệu lực (kèm nguồn ENV/CUSTOM)")
    @GetMapping("/settings")
    public List<RuntimeAiConfig.SettingItem> settings() {
        return runtime.effectiveSettings();
    }

    @Operation(summary = "Đổi giá trị một cấu hình AI runtime")
    @PutMapping("/settings")
    public RuntimeAiConfig.SettingItem updateSetting(@RequestBody SettingsUpdateRequest request) {
        if (request == null) {
            throw new com.bookstore.common.exception.BadRequestException("Thiếu dữ liệu cấu hình.");
        }
        runtime.put(request.key(), request.value());
        return runtime.effectiveSettings().stream()
                .filter(item -> item.key().equals(request.key() == null ? null : request.key().trim()))
                .findFirst()
                .orElse(null);
    }

    @Operation(summary = "Xoá cấu hình AI (trở về mặc định env)")
    @DeleteMapping("/settings/{key}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteSetting(@PathVariable String key) {
        runtime.delete(key);
    }

    @Operation(summary = "Thống kê tài liệu + job vector đồng bộ")
    @GetMapping("/vector-stats")
    public VectorStatsResponse vectorStatsEndpoint() {
        return new VectorStatsResponse(documentStats(), vectorStats());
    }

    @Operation(summary = "Chạy đánh giá RAG trên tài liệu thật (grounded rate + latency)")
    @PostMapping("/eval/run")
    public AiEvalReport runEval() {
        return evalService.run();
    }

    private DocumentStats documentStats() {
        long completed = documentRepository.countBySyncStatusAndDeletedFalse(SyncStatus.COMPLETED);
        long processing = documentRepository.countBySyncStatusAndDeletedFalse(SyncStatus.PROCESSING);
        long pending = documentRepository.countBySyncStatusAndDeletedFalse(SyncStatus.PENDING);
        long failed = documentRepository.countBySyncStatusAndDeletedFalse(SyncStatus.FAILED);
        return new DocumentStats(completed + processing + pending + failed,
                completed, processing, pending, failed, chunkRepository.count());
    }

    private VectorStats vectorStats() {
        return new VectorStats(documentVectorStoreProvider.getIfAvailable() != null,
                vectorSyncJobRepository.countByStatus(JobStatus.PENDING),
                vectorSyncJobRepository.countByStatus(JobStatus.PROCESSING),
                vectorSyncJobRepository.countByStatus(JobStatus.COMPLETED),
                vectorSyncJobRepository.countByStatus(JobStatus.FAILED));
    }

    public record AiOverviewResponse(RagMetrics.Snapshot metrics,
                                     ConversationStats conversations,
                                     LlmInfo llm,
                                     ConfigSummary config,
                                     DocumentStats documents,
                                     VectorStats vector) {
    }

    public record ConversationStats(long total, long distinctUsers, long today,
                                    long likes, long dislikes, long messagesToday) {
    }

    public record LlmInfo(String provider, String model, double temperature, int maxTokens, long timeoutMs) {
    }

    public record ConfigSummary(int advisorCandidateTopK, int advisorMaxRecommendations,
                                int ragTopK, double ragScoreThreshold,
                                boolean rateLimitEnabled, int rateLimitPerUser, int rateLimitAdmin) {
    }

    public record DocumentStats(long total, long completed, long processing, long pending,
                                long failed, long chunks) {
    }

    public record VectorStats(boolean qdrantEnabled, long pending, long processing,
                              long completed, long failed) {
    }

    public record VectorStatsResponse(DocumentStats documents, VectorStats vector) {
    }

    public record SettingsUpdateRequest(String key, String value) {
    }
}