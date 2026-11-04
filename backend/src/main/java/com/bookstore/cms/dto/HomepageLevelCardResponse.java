package com.bookstore.cms.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class HomepageLevelCardResponse {
  private Long id;
  private String title;
  private String subtitle;
  private String description;
  private String iconKey;
  private String colorClass;
  private String imageUrl;
  private String link;
  private Integer orderIndex;
}
