package com.bookstore.document;

import com.bookstore.vector.JobOperation;
import com.bookstore.vector.JobTargetType;
import com.bookstore.vector.JobStatus;
import com.bookstore.vector.VectorSyncJob;
import com.bookstore.vector.VectorSyncJobRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

/**
 * Triển khai {@link DocumentVectorIndexer}: ghi job vào {@code vector_sync_jobs}
 * ({@code target_type = DOCUMENT}) để worker xử lý nền — chỉ thao tác DB nhẹ, chạy
 * trong giao dịch của module document để commit/rollback cùng nghiệp vụ (docs/10 §9).
 */
@Service
public class DocumentVectorJobService implements DocumentVectorIndexer {

    private static final int DEFAULT_MAX_ATTEMPTS = 5;

    private final VectorSyncJobRepository jobRepository;

    public DocumentVectorJobService(VectorSyncJobRepository jobRepository) {
        this.jobRepository = jobRepository;
    }

    @Override
    public void enqueueUpsert(UUID documentId) {
        enqueue(documentId, JobOperation.UPSERT);
    }

    @Override
    public void enqueueDelete(UUID documentId) {
        enqueue(documentId, JobOperation.DELETE);
    }

    private void enqueue(UUID documentId, JobOperation operation) {
        if (documentId == null) {
            return;
        }
        VectorSyncJob job = new VectorSyncJob();
        job.setTargetType(JobTargetType.DOCUMENT);
        job.setTargetId(documentId);
        job.setOperation(operation);
        job.setStatus(JobStatus.PENDING);
        job.setAttempts(0);
        job.setMaxAttempts(DEFAULT_MAX_ATTEMPTS);
        job.setNextRetryAt(Instant.now());
        jobRepository.save(job);
    }
}