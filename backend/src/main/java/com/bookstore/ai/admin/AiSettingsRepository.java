package com.bookstore.ai.admin;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AiSettingsRepository extends JpaRepository<AiSetting, String> {
}