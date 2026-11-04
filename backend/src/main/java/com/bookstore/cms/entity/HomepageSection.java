package com.bookstore.cms.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.time.LocalDateTime;

@Entity
@Table(name = "homepage_sections")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class HomepageSection {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "section_key", nullable = false, unique = true, length = 80)
  private String sectionKey;

  @Column(name = "section_type", nullable = false, length = 40)
  private String sectionType;

  @Column(length = 160)
  private String title;

  @Column(length = 255)
  private String subtitle;

  @Column(columnDefinition = "TEXT")
  private String description;

  @Column(name = "is_enabled")
  @Builder.Default
  private Boolean isEnabled = true;

  @Column(name = "sort_order")
  @Builder.Default
  private Integer sortOrder = 0;

  @Column(name = "show_title")
  @Builder.Default
  private Boolean showTitle = true;

  @Column(length = 255)
  private String href;

  @Column(name = "icon_key", length = 60)
  private String iconKey;

  @Column(name = "accent_class", length = 120)
  private String accentClass;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "query_config", columnDefinition = "jsonb")
  private String queryConfig;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "ui_config", columnDefinition = "jsonb")
  private String uiConfig;

  @Column(name = "created_at")
  private LocalDateTime createdAt;

  @Column(name = "updated_at")
  private LocalDateTime updatedAt;

  @PrePersist
  protected void onCreate() {
    createdAt = LocalDateTime.now();
    updatedAt = LocalDateTime.now();
  }

  @PreUpdate
  protected void onUpdate() {
    updatedAt = LocalDateTime.now();
  }
}
