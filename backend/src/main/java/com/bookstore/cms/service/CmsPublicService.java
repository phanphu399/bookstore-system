package com.bookstore.cms.service;

import com.bookstore.cms.dto.HomepageConfigResponse;
import com.bookstore.cms.dto.HomepageLevelCardResponse;
import com.bookstore.cms.dto.HomepageSectionResponse;
import com.bookstore.cms.dto.FlashSaleCampaignResponse;
import com.bookstore.cms.dto.SiteSettingsResponse;
import com.bookstore.cms.entity.SiteSettings;
import com.bookstore.cms.repository.FlashSaleCampaignRepository;
import com.bookstore.cms.repository.HomepageLevelCardRepository;
import com.bookstore.cms.repository.HomepageSectionRepository;
import com.bookstore.cms.repository.SiteSettingsRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CmsPublicService {
  private final SiteSettingsRepository siteSettingsRepository;
  private final HomepageSectionRepository homepageSectionRepository;
  private final FlashSaleCampaignRepository flashSaleCampaignRepository;
  private final HomepageLevelCardRepository homepageLevelCardRepository;

  @Transactional(readOnly = true)
  public SiteSettingsResponse getSiteSettings() {
    return siteSettingsRepository.findFirstByIsActiveTrue()
      .map(CmsPublicService::toSiteSettings)
      .orElseGet(() -> SiteSettingsResponse.builder()
        .siteName("SmartBook")
        .copyrightText("© 2026 SmartBook. All rights reserved.")
        .build());
  }

  @Transactional(readOnly = true)
  public HomepageConfigResponse getHomepageConfig() {
    // "Giờ flash sale" phải chấm theo UTC: startAt/endAt là LocalDateTime lưu chữ số UTC
    // (admin gửi ISO kèm Z, Jackson cắt offset). Dùng LocalDateTime.now() (mặc định múi giờ
    // JVM) thì trên Render (UTC) đúng, còn chạy dev máy Việt Nam sẽ lệch 7 giờ.
    LocalDateTime now = LocalDateTime.now(java.time.ZoneOffset.UTC);
    List<HomepageSectionResponse> sections = homepageSectionRepository
      .findByIsEnabledTrueOrderBySortOrderAsc()
      .stream().map(CmsPublicServiceMapper::toSection).collect(Collectors.toList());
    FlashSaleCampaignResponse flashSale = flashSaleCampaignRepository
      .findActiveNow(now).stream().findFirst()
      .map(CmsPublicServiceMapper::toFlashSale).orElse(null);
    List<HomepageLevelCardResponse> levelCards = homepageLevelCardRepository
      .findByIsActiveTrueOrderByOrderIndexAsc()
      .stream().map(CmsPublicServiceMapper::toLevel).collect(Collectors.toList());
    return HomepageConfigResponse.builder()
      .sections(sections)
      .flashSale(flashSale)
      .levelCards(levelCards)
      .build();
  }

  static SiteSettingsResponse toSiteSettings(SiteSettings s) {
    return SiteSettingsResponse.builder()
      .siteName(s.getSiteName())
      .siteLogoUrl(s.getSiteLogoUrl())
      .siteFaviconUrl(s.getSiteFaviconUrl())
      .hotline(s.getHotline())
      .email(s.getEmail())
      .address(s.getAddress())
      .footerText(s.getFooterText())
      .footerHtml(s.getFooterHtml())
      .facebookUrl(s.getFacebookUrl())
      .instagramUrl(s.getInstagramUrl())
      .tiktokUrl(s.getTiktokUrl())
      .youtubeUrl(s.getYoutubeUrl())
      .zaloUrl(s.getZaloUrl())
      .mapEmbedUrl(s.getMapEmbedUrl())
      .copyrightText(s.getCopyrightText())
      .metaTitle(s.getMetaTitle())
      .metaDescription(s.getMetaDescription())
      .themePrimary(s.getThemePrimary())
      .build();
  }
}