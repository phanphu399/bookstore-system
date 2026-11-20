package com.bookstore.cms.service;

import com.bookstore.cms.dto.FlashSaleCampaignResponse;
import com.bookstore.cms.dto.HomepageLevelCardResponse;
import com.bookstore.cms.dto.HomepageSectionResponse;
import com.bookstore.cms.entity.FlashSaleCampaign;
import com.bookstore.cms.entity.HomepageLevelCard;
import com.bookstore.cms.entity.HomepageSection;

final class CmsPublicServiceMapper {
  private CmsPublicServiceMapper() {}

  static HomepageSectionResponse toSection(HomepageSection e) {
    return HomepageSectionResponse.builder()
      .id(e.getId())
      .sectionKey(e.getSectionKey())
      .sectionType(e.getSectionType())
      .title(e.getTitle())
      .subtitle(e.getSubtitle())
      .description(e.getDescription())
      .isEnabled(e.getIsEnabled())
      .sortOrder(e.getSortOrder())
      .showTitle(e.getShowTitle())
      .href(e.getHref())
      .iconKey(e.getIconKey())
      .accentClass(e.getAccentClass())
      .queryConfig(e.getQueryConfig())
      .uiConfig(e.getUiConfig())
      .build();
  }

  static FlashSaleCampaignResponse toFlashSale(FlashSaleCampaign f) {
    return FlashSaleCampaignResponse.builder()
      .id(f.getId())
      .name(f.getName())
      .isActive(f.getIsActive())
      .startAt(f.getStartAt())
      .endAt(f.getEndAt())
      .description(f.getDescription())
      .bannerImageUrl(f.getBannerImageUrl())
      .bannerLink(f.getBannerLink())
      .build();
  }

  static HomepageLevelCardResponse toLevel(HomepageLevelCard c) {
    return HomepageLevelCardResponse.builder()
      .id(c.getId())
      .title(c.getTitle())
      .subtitle(c.getSubtitle())
      .description(c.getDescription())
      .iconKey(c.getIconKey())
      .colorClass(c.getColorClass())
      .imageUrl(c.getImageUrl())
      .link(c.getLink())
      .orderIndex(c.getOrderIndex())
      .build();
  }
}