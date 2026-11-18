package com.elearning.ai_service.dto.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class CourseClientDto {
    private String id;
    private String teacherId;
    private String title;
    private String description;
    private String thumbnailUrl;
    private String level;
    private List<String> tags;
    private Boolean isFree;
    private BigDecimal price;
    private String publishStatus;
}
