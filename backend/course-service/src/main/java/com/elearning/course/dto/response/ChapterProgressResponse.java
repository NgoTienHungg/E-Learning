package com.elearning.course.dto.response;

import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ChapterProgressResponse {
    private String id;
    private String chapterId;
    private String chapterTitle;
    private Integer orderIndex;
    private BigDecimal progressPercentage;
    private Boolean isCompleted;
    private LocalDateTime updatedAt;
    private List<LearningProgressResponse> lessons;
}
