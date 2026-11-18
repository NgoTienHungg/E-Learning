package com.elearning.paymentservice.repository;

public interface CourseRevenueProjection {
    String getCourseId();
    Double getRevenue();
    Long getPaidOrders();
}
