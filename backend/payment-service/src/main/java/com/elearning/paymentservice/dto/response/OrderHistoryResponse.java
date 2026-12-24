package com.elearning.paymentservice.dto.response;

import lombok.Builder;
import lombok.Value;

import java.time.LocalDateTime;

@Value
@Builder
public class OrderHistoryResponse {
    String orderId;
    String studentName;
    String studentId;
    String studentEmail;
    String courseId;
    String courseTitle;
    Double amount;
    String status;
    int enrollmentRetryCount;
    String enrollmentLastError;
    LocalDateTime enrollmentLastAttemptAt;
    LocalDateTime enrollmentNextRetryAt;
    boolean enrollmentNeedsAttention;
    LocalDateTime createdAt;
    LocalDateTime updatedAt;
}
