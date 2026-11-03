package com.bookstore.ai.metrics;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * Observability nhẹ cho PDF RAG (docs/09-rag-design.md §7) — dựa trên Micrometer. Ở runtime
 * Spring đăng ký metric vào {@link MeterRegistry} quản lý chung (visible qua actuator/metrics,
 * hoặc registry Prometheus nếu có); constructor không tham số dùng cho test đơn vị.
 */
@Component
public class RagMetrics {

    private final MeterRegistry registry;

    private final Counter ragQueries;
    private final Counter ragNoContext;
    private final Counter ragRefused;
    private final Counter ragFallback;
    private final Counter ragErrors;
    private final Timer ragLatency;
    private final Counter ingestSuccess;
    private final Counter ingestFailed;
    private final Timer ingestLatency;

    @Autowired
    public RagMetrics(MeterRegistry registry) {
        this.registry = registry;
        this.ragQueries = registry.counter("bookstore.rag.queries");
        this.ragNoContext = registry.counter("bookstore.rag.no_context");
        this.ragRefused = registry.counter("bookstore.rag.refused");
        this.ragFallback = registry.counter("bookstore.rag.fallback");
        this.ragErrors = registry.counter("bookstore.rag.errors");
        this.ragLatency = Timer.builder("bookstore.rag.latency")
                .publishPercentileHistogram()
                .register(registry);
        this.ingestSuccess = registry.counter("bookstore.ingest.success");
        this.ingestFailed = registry.counter("bookstore.ingest.failed");
        this.ingestLatency = Timer.builder("bookstore.ingest.latency")
                .publishPercentileHistogram()
                .register(registry);
    }

    public RagMetrics() {
        this(new SimpleMeterRegistry());
    }

    public MeterRegistry registry() {
        return registry;
    }

    public void recordRagQuery(long durationMs) {
        ragQueries.increment();
        ragLatency.record(durationMs, TimeUnit.MILLISECONDS);
    }

    public void recordRagNoContext() {
        ragNoContext.increment();
    }

    public void recordRagRefused() {
        ragRefused.increment();
    }

    public void recordRagFallback() {
        ragFallback.increment();
    }

    public void recordRagError() {
        ragErrors.increment();
    }

    public void recordIngestSuccess(long durationMs) {
        ingestSuccess.increment();
        ingestLatency.record(durationMs, TimeUnit.MILLISECONDS);
    }

    public void recordIngestFailed(long durationMs) {
        ingestFailed.increment();
        ingestLatency.record(durationMs, TimeUnit.MILLISECONDS);
    }

    /** Ảnh chụp số liệu cho Admin AI (giá trị in-memory từ lúc khởi động). */
    public Snapshot snapshot() {
        return new Snapshot(
                (long) ragQueries.count(),
                (long) ragNoContext.count(),
                (long) ragRefused.count(),
                (long) ragFallback.count(),
                (long) ragErrors.count(),
                (long) ingestSuccess.count(),
                (long) ingestFailed.count(),
                ragLatency.mean(TimeUnit.MILLISECONDS),
                ragLatency.max(TimeUnit.MILLISECONDS),
                ingestLatency.mean(TimeUnit.MILLISECONDS),
                ingestLatency.max(TimeUnit.MILLISECONDS));
    }

    public record Snapshot(long ragQueries, long noContext, long refused, long fallback, long errors,
                           long ingestSuccess, long ingestFailed,
                           double ragMeanMs, double ragMaxMs,
                           double ingestMeanMs, double ingestMaxMs) {
    }
}