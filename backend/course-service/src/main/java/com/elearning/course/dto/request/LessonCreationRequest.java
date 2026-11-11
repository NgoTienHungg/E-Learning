package com.elearning.course.dto.request;

import com.elearning.course.enums.LessonType;
import jakarta.validation.constraints.NotBlank;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LessonCreationRequest {
    @NotBlank(message = "Title is required")
    private String title;

    @Builder.Default
    private LessonType type = LessonType.VIDEO;

    private String videoUrl;
    private String documentUrl;
    private Integer duration;
    private Integer quizQuestionCount;
    private Integer orderIndex;
    private Boolean isPreview;
    private Boolean allowSeeking;
}
