package com.elearning.course.dto.response;

import com.elearning.course.enums.EnrollmentStatus;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EnrollmentResponse {
    private String id;
    private String studentId;
    private String courseId;
    private String courseTitle;
    private String courseThumbnailUrl;
    private String activationCode;
    private BigDecimal progressPercentage;
    private EnrollmentStatus enrollmentStatus;
    private LocalDateTime enrolledAt;
    private LocalDateTime updatedAt;
}
