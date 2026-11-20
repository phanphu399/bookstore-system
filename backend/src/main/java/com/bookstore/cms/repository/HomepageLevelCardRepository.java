package com.bookstore.cms.repository;

import com.bookstore.cms.entity.HomepageLevelCard;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface HomepageLevelCardRepository extends JpaRepository<HomepageLevelCard, Long> {
  List<HomepageLevelCard> findByIsActiveTrueOrderByOrderIndexAsc();
}
