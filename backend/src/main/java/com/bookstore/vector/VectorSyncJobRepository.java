package com.bookstore.vector;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface VectorSyncJobRepository extends JpaRepository<VectorSyncJob, UUID> {

    long countByStatus(JobStatus status);
}
