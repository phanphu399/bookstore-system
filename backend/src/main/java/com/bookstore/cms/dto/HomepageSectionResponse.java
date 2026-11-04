package com.bookstore.cms.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonRawValue;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class HomepageSectionResponse {
  private Long id;
  private String sectionKey;
  private String sectionType;
  private String title;
  private String subtitle;
  private String description;
  private Boolean isEnabled;
  private Integer sortOrder;
  private Boolean showTitle;
  private String href;
  private String iconKey;
  private String accentClass;
  @JsonRawValue
  private String queryConfig;
  @JsonRawValue
  private String uiConfig;
}
