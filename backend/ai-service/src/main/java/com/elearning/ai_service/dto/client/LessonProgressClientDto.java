package com.elearning.ai_service.dto.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class LessonProgressClientDto {
    private String id;
    private String lessonId;
    private String lessonTitle;
    private Integer orderIndex;
    private String type;
    private Integer duration;
    private String completionStatus;
    private LocalDateTime completedAt;
}
