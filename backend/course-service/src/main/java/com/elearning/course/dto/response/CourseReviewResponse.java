package com.elearning.course.dto.response;

import lombok.*;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CourseReviewResponse {
    private String id;
    private String courseId;
    private String studentId;
    private Integer rating;
    private String comment;
    private LocalDateTime createdAt;
}
