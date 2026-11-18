package com.elearning.ai_service.dto.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class EnrollmentClientDto {
    private String id;
    private String studentId;
    private String courseId;
    private String courseTitle;
    private String courseThumbnailUrl;
    private BigDecimal progressPercentage;
    private String enrollmentStatus;
    private LocalDateTime enrolledAt;
}
