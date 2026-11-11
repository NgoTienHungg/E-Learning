package com.elearning.paymentservice.client;

import com.elearning.paymentservice.dto.request.PaidEnrollmentRequest;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

@FeignClient(name = "course-service", contextId = "paidEnrollmentClient", path = "/api/v1/enrollments")
public interface PaidEnrollmentClient {
    @PostMapping("/paid")
    void enrollPaidCourse(
            @RequestHeader("X-Internal-Api-Key") String apiKey,
            @RequestBody PaidEnrollmentRequest request);
}
