package com.elearning.course.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.*;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ChapterResponse {
    private String id;
    private String courseId;
    private String title;
    private Integer orderIndex;
    private List<LessonResponse> lessons;
}
