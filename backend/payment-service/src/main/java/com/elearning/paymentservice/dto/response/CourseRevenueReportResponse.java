package com.elearning.paymentservice.dto.response;

import lombok.Builder;
import lombok.Value;

import java.util.List;

@Value
@Builder
public class CourseRevenueReportResponse {
    List<CourseRevenueItemResponse> items;
    Double totalRevenue;
    Long paidOrders;
    int currentPage;
    int pageSize;
    long totalItems;
    int totalPages;
}
