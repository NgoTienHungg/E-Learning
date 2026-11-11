package com.elearning.paymentservice.dto.request;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class PaidEnrollmentRequest {
    private String courseId;
    private String studentId;
}
