package com.bookstore.cms.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class SiteSettingsResponse {
  private String siteName;
  private String siteLogoUrl;
  private String siteFaviconUrl;
  private String hotline;
  private String email;
  private String address;
  private String footerText;
  private String footerHtml;
  private String facebookUrl;
  private String instagramUrl;
  private String tiktokUrl;
  private String youtubeUrl;
  private String zaloUrl;
  private String mapEmbedUrl;
  private String copyrightText;
  private String metaTitle;
  private String metaDescription;
  private String themePrimary;
}
