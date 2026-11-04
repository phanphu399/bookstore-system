package com.bookstore.cms.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class FlashSaleCampaignResponse {
  private Long id;
  private String name;
  private Boolean isActive;
  private LocalDateTime startAt;
  private LocalDateTime endAt;
  private String description;
  private String bannerImageUrl;
  private String bannerLink;
}
