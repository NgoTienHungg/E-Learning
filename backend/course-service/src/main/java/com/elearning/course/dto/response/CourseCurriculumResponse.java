package com.elearning.course.dto.response;

import lombok.*;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CourseCurriculumResponse {
    private String id;
    private String title;
    private String teacherId;
    private List<ChapterResponse> chapters;
}
