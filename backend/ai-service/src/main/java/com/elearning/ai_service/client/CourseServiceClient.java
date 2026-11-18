package com.elearning.ai_service.client;

import com.elearning.ai_service.config.AiClientConfiguration;
import com.elearning.ai_service.dto.client.*;
import elearning.common.dto.ApiResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

@FeignClient(name = "course-service", configuration = AiClientConfiguration.class)
public interface CourseServiceClient {

    @GetMapping("/api/v1/courses")
    ApiResponse<List<CourseClientDto>> getCourses(
            @RequestParam(value = "search", required = false) String search,
            @RequestParam(value = "querySearch", required = false) String querySearch,
            @RequestParam(value = "level", required = false) String level,
            @RequestParam(value = "isFree", required = false) Boolean isFree,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "10") int size
    );

    @GetMapping("/api/v1/courses/{id}")
    ApiResponse<CourseClientDto> getCourseById(@PathVariable("id") String id);

    @GetMapping("/api/v1/courses/{id}/curriculum")
    ApiResponse<CourseCurriculumClientDto> getCurriculum(@PathVariable("id") String id);

    @GetMapping("/api/v1/enrollments/my-courses")
    ApiResponse<PageResponse<EnrollmentClientDto>> getMyEnrollments(
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") int size
    );

    @GetMapping("/api/v1/enrollments/courses/{courseId}/progress")
    ApiResponse<CourseProgressClientDto> getCourseProgress(@PathVariable("courseId") String courseId);
}
