package com.elearning.course.dto.response;

import com.elearning.course.enums.LessonType;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LessonResponse {
    private String id;
    private String chapterId;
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
