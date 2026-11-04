package com.bookstore.cms.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class HomepageConfigResponse {
  private List<HomepageSectionResponse> sections;
  private FlashSaleCampaignResponse flashSale;
  private List<HomepageLevelCardResponse> levelCards;
}