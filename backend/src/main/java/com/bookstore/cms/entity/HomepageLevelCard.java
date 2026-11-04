package com.bookstore.cms.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "homepage_level_cards")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class HomepageLevelCard {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, length = 80)
  private String title;

  @Column(length = 120)
  private String subtitle;

  @Column(columnDefinition = "TEXT")
  private String description;

  @Column(name = "icon_key", length = 60)
  private String iconKey;

  @Column(name = "color_class", length = 120)
  private String colorClass;

  @Column(name = "image_url", length = 512)
  private String imageUrl;

  @Column(length = 255)
  private String link;

  @Column(name = "order_index")
  @Builder.Default
  private Integer orderIndex = 0;

  @Column(name = "is_active")
  @Builder.Default
  private Boolean isActive = true;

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
