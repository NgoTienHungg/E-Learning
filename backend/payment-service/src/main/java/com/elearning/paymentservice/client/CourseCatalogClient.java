package com.elearning.paymentservice.client;

import com.elearning.paymentservice.dto.response.CourseCatalogApiResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "course-service", contextId = "courseCatalogClient", path = "/api/v1/courses")
public interface CourseCatalogClient {
    @GetMapping("/{courseId}")
    CourseCatalogApiResponse getCourse(@PathVariable("courseId") String courseId);

    @GetMapping("/admin/{courseId}")
    CourseCatalogApiResponse getAdminCourse(@PathVariable("courseId") String courseId);
}
