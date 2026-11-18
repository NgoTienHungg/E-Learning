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
public class ChapterProgressClientDto {
    private String id;
    private String chapterId;
    private String chapterTitle;
    private Integer orderIndex;
    private BigDecimal progressPercentage;
    private Boolean isCompleted;
    private List<LessonProgressClientDto> lessons;
}
