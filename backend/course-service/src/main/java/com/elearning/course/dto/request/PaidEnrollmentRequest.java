package com.elearning.course.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class PaidEnrollmentRequest {
    @NotBlank(message = "Course ID is required")
    private String courseId;

    @NotBlank(message = "Student ID is required")
    private String studentId;
}
