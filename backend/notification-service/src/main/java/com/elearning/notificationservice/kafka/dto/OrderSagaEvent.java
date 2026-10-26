package com.elearning.notificationservice.kafka.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OrderSagaEvent {
    private String eventType;
    private String orderId;
    private String studentId;
    private String courseId;
    private String courseName;
    private String activationCode;
    private String studentName;
    private String email;
    private String failureReason;
}
