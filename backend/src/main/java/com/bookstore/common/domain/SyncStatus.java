package com.bookstore.common.domain;

/** Trạng thái đồng bộ vector cho book/document (docs/06 §4). */
public enum SyncStatus {
    PENDING, PROCESSING, COMPLETED, FAILED
}