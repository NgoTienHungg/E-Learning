package com.elearning.ai_service.dto.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class LessonClientDto {
    private String id;
    private String chapterId;
    private String title;
    private String type;
    private Integer duration;
    private Integer orderIndex;
    private Integer quizQuestionCount;
}
