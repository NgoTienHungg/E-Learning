package com.elearning.meeting.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@FeignClient(
        name = "course-service",
        contextId = "meetingCourseClient",
        path = "/api/v1/internal/meetings")
public interface CourseServiceFeignClient {

    @GetMapping("/courses/{courseId}/roster")
    InternalApiResponse<CourseDetails> getCourseRoster(
            @PathVariable("courseId") String courseId,
            @RequestHeader("X-Internal-Api-Key") String apiKey);

    @GetMapping("/students/{studentId}/courses")
    InternalApiResponse<List<String>> getStudentCourseIds(
            @PathVariable("studentId") String studentId,
            @RequestHeader("X-Internal-Api-Key") String apiKey);

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    class InternalApiResponse<T> {
        private Integer code;
        private String message;
        private T data;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    class CourseDetails {
        private String courseId;
        private String courseTitle;
        private String teacherId;
        private List<String> studentIds;
    }
}
