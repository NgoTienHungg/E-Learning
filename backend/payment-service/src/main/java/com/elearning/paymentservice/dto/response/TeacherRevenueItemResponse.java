package com.elearning.paymentservice.dto.response;

import lombok.Builder;
import lombok.Value;

@Value
@Builder
public class TeacherRevenueItemResponse {
    String teacherId;
    String teacherName;
    String teacherEmail;
    Double revenue;
    Long paidOrders;
}
