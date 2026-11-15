package com.elearning.paymentservice.dto.response;

import lombok.Builder;
import lombok.Value;

@Value
@Builder
public class CourseRevenueItemResponse {
    String courseId;
    String courseTitle;
    Double revenue;
    Long paidOrders;
}
