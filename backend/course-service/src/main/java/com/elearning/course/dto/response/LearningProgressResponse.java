package com.elearning.course.dto.response;

import com.elearning.course.enums.CompletionStatus;
import com.elearning.course.enums.LessonType;
import com.elearning.course.enums.VideoStatus;
import lombok.*;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LearningProgressResponse {
    private String id;
    private String lessonId;
    private String lessonTitle;
    private Integer orderIndex;
    private LessonType type;
    private String videoUrl;
    private VideoStatus videoStatus;
    private String documentUrl;
    private Integer duration;
    private Integer quizQuestionCount;
    private Boolean isPreview;
    private Boolean allowSeeking;
    private CompletionStatus completionStatus;
    private LocalDateTime completedAt;
}
