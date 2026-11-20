package com.bookstore.cms.repository;

import com.bookstore.cms.entity.FlashSaleCampaign;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.List;

public interface FlashSaleCampaignRepository extends JpaRepository<FlashSaleCampaign, Long> {
  @Query("SELECT f FROM FlashSaleCampaign f WHERE f.isActive = true " +
    "AND (f.startAt IS NULL OR f.startAt <= :now) " +
    "AND (f.endAt IS NULL OR f.endAt >= :now) " +
    "ORDER BY f.priority ASC, f.id ASC")
  List<FlashSaleCampaign> findActiveNow(LocalDateTime now);
}