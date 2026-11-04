package com.bookstore.cms.repository;

import com.bookstore.cms.entity.HomepageSection;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface HomepageSectionRepository extends JpaRepository<HomepageSection, Long> {
  List<HomepageSection> findByIsEnabledTrueOrderBySortOrderAsc();
  Optional<HomepageSection> findBySectionKey(String sectionKey);
}
