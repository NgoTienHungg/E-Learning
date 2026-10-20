package com.elearning.course.dto.response;

import com.elearning.course.enums.EnrollmentStatus;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CourseProgressResponse {
    private String enrollmentId;
    private String studentId;
    private String courseId;
    private String courseTitle;
    private Boolean allowSeeking;
    private BigDecimal progressPercentage;
    private EnrollmentStatus enrollmentStatus;
    private LocalDateTime enrolledAt;
    private LocalDateTime updatedAt;
    private List<ChapterProgressResponse> chapters;
}
