package com.bookstore.vector;

import com.bookstore.book.BookVectorIndexer;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

/**
 * Triển khai {@link BookVectorIndexer}: ghi job vào {@code vector_sync_jobs} để worker
 * xử lý nền. Chỉ là thao tác DB nhẹ, chạy trong giao dịch của module book nên job
 * được commit/rollback cùng thay đổi sách (docs/10-qdrant-design.md §9).
 */
@Service
public class VectorSyncService implements BookVectorIndexer {

    private static final int DEFAULT_MAX_ATTEMPTS = 5;

    private final VectorSyncJobRepository jobRepository;

    public VectorSyncService(VectorSyncJobRepository jobRepository) {
        this.jobRepository = jobRepository;
    }

    @Override
    public void enqueueUpsert(UUID bookId) {
        enqueue(bookId, JobOperation.UPSERT);
    }

    @Override
    public void enqueueDelete(UUID bookId) {
        enqueue(bookId, JobOperation.DELETE);
    }

    @Override
    public void enqueueRebuild(UUID bookId) {
        enqueue(bookId, JobOperation.REBUILD);
    }

    private void enqueue(UUID bookId, JobOperation operation) {
        if (bookId == null) {
            return;
        }
        VectorSyncJob job = new VectorSyncJob();
        job.setTargetType(JobTargetType.BOOK);
        job.setTargetId(bookId);
        job.setOperation(operation);
        job.setStatus(JobStatus.PENDING);
        job.setAttempts(0);
        job.setMaxAttempts(DEFAULT_MAX_ATTEMPTS);
        job.setNextRetryAt(Instant.now());
        jobRepository.save(job);
    }
}
