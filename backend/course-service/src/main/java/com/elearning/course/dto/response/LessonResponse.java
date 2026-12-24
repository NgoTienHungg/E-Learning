package com.elearning.course.dto.response;

import com.elearning.course.enums.LessonType;
import com.elearning.course.enums.VideoStatus;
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
    private VideoStatus videoStatus;
    private String documentUrl;
    private Integer duration;
    private Integer quizQuestionCount;
    private Integer orderIndex;
    private Boolean isPreview;
    private Boolean allowSeeking;
}
