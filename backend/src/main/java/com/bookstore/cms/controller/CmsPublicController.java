package com.bookstore.cms.controller;

import com.bookstore.cms.dto.HomepageConfigResponse;
import com.bookstore.cms.dto.SiteSettingsResponse;
import com.bookstore.cms.service.CmsPublicService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class CmsPublicController {
  private final CmsPublicService cmsPublicService;

  @GetMapping({"/public/site-settings", "/site-settings"})
  public SiteSettingsResponse getSiteSettings() {
    return cmsPublicService.getSiteSettings();
  }

  @GetMapping("/public/homepage-config")
  public HomepageConfigResponse getHomepageConfig() {
    return cmsPublicService.getHomepageConfig();
  }
}
