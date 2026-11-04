package com.bookstore.cms.repository;

import com.bookstore.cms.entity.SiteSettings;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface SiteSettingsRepository extends JpaRepository<SiteSettings, Long> {
  Optional<SiteSettings> findFirstByIsActiveTrue();
}
