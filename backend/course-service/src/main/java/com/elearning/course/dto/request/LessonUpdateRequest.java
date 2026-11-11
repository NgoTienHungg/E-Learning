package com.elearning.course.dto.request;

import com.elearning.course.enums.LessonType;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LessonUpdateRequest {
    private String title;
    private LessonType type;
    private String videoUrl;
    private String documentUrl;
    private Integer duration;
    private Integer quizQuestionCount;
    private Integer orderIndex;
    private Boolean isPreview;
    private Boolean allowSeeking;
}
