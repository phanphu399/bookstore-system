package com.bookstore.search;

import com.bookstore.book.BookLevel;
import com.bookstore.common.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Một lần tìm kiếm của khách (V58).
 *
 * <p>Bảng này chỉ ghi, không sửa: mỗi lượt tìm là một dòng để thống kê được "ai đang tìm
 * gì, có tìm ra hàng không". Không liên kết bắt buộc với {@code users} để khách ẩn danh
 * vẫn được ghi lại.
 */
@Entity
@Table(name = "search_logs")
public class SearchLog extends BaseEntity {

    @Column(name = "user_id")
    private UUID userId;

    @Column(name = "anonymous_id", length = 64)
    private String anonymousId;

    @Column(nullable = false, length = 500)
    private String query;

    /** Từ khoá đã bỏ dấu/hạ chữ thường, dùng để gom nhóm trong báo cáo. */
    @Column(name = "normalized_query", nullable = false, length = 500)
    private String normalizedQuery;

    @Column(name = "result_count", nullable = false)
    private int resultCount;

    @Column(nullable = false)
    private int page = 1;

    @Column(name = "search_mode", nullable = false, length = 20)
    private String searchMode = "browse";

    @Column(name = "sort_option", length = 30)
    private String sortOption;

    @Column(name = "category_id")
    private UUID categoryId;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.NAMED_ENUM)
    @Column(name = "level", length = 20)
    private BookLevel level;

    @Column(name = "min_price", precision = 12, scale = 2)
    private BigDecimal minPrice;

    @Column(name = "max_price", precision = 12, scale = 2)
    private BigDecimal maxPrice;

    @Column(name = "min_rating", precision = 3, scale = 2)
    private BigDecimal minRating;

    @Column(name = "available_only", nullable = false)
    private boolean availableOnly;

    @Column(length = 45)
    private String ip;

    public UUID getUserId() {
        return userId;
    }

    public void setUserId(UUID userId) {
        this.userId = userId;
    }

    public String getAnonymousId() {
        return anonymousId;
    }

    public void setAnonymousId(String anonymousId) {
        this.anonymousId = anonymousId;
    }

    public String getQuery() {
        return query;
    }

    public void setQuery(String query) {
        this.query = query;
    }

    public String getNormalizedQuery() {
        return normalizedQuery;
    }

    public void setNormalizedQuery(String normalizedQuery) {
        this.normalizedQuery = normalizedQuery;
    }

    public int getResultCount() {
        return resultCount;
    }

    public void setResultCount(int resultCount) {
        this.resultCount = resultCount;
    }

    public int getPage() {
        return page;
    }

    public void setPage(int page) {
        this.page = page;
    }

    public String getSearchMode() {
        return searchMode;
    }

    public void setSearchMode(String searchMode) {
        this.searchMode = searchMode;
    }

    public String getSortOption() {
        return sortOption;
    }

    public void setSortOption(String sortOption) {
        this.sortOption = sortOption;
    }

    public UUID getCategoryId() {
        return categoryId;
    }

    public void setCategoryId(UUID categoryId) {
        this.categoryId = categoryId;
    }

    public BookLevel getLevel() {
        return level;
    }

    public void setLevel(BookLevel level) {
        this.level = level;
    }

    public BigDecimal getMinPrice() {
        return minPrice;
    }

    public void setMinPrice(BigDecimal minPrice) {
        this.minPrice = minPrice;
    }

    public BigDecimal getMaxPrice() {
        return maxPrice;
    }

    public void setMaxPrice(BigDecimal maxPrice) {
        this.maxPrice = maxPrice;
    }

    public BigDecimal getMinRating() {
        return minRating;
    }

    public void setMinRating(BigDecimal minRating) {
        this.minRating = minRating;
    }

    public boolean isAvailableOnly() {
        return availableOnly;
    }

    public void setAvailableOnly(boolean availableOnly) {
        this.availableOnly = availableOnly;
    }

    public String getIp() {
        return ip;
    }

    public void setIp(String ip) {
        this.ip = ip;
    }
}