package com.bookstore.cms.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "site_settings")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SiteSettings {
  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "site_name", nullable = false, length = 120)
  private String siteName;

  @Column(name = "site_logo_url", length = 512)
  private String siteLogoUrl;

  @Column(name = "site_favicon_url", length = 512)
  private String siteFaviconUrl;

  @Column(length = 40)
  private String hotline;

  @Column(length = 120)
  private String email;

  @Column(length = 512)
  private String address;

  @Column(name = "footer_text", columnDefinition = "TEXT")
  private String footerText;

  @Column(name = "footer_html", columnDefinition = "TEXT")
  private String footerHtml;

  @Column(name = "facebook_url", length = 512)
  private String facebookUrl;

  @Column(name = "instagram_url", length = 512)
  private String instagramUrl;

  @Column(name = "tiktok_url", length = 512)
  private String tiktokUrl;

  @Column(name = "youtube_url", length = 512)
  private String youtubeUrl;

  @Column(name = "zalo_url", length = 512)
  private String zaloUrl;

  @Column(name = "map_embed_url", length = 512)
  private String mapEmbedUrl;

  @Column(name = "copyright_text", length = 255)
  private String copyrightText;

  @Column(name = "meta_title", length = 160)
  private String metaTitle;

  @Column(name = "meta_description", length = 255)
  private String metaDescription;

  @Column(name = "theme_primary", length = 32)
  private String themePrimary;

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
