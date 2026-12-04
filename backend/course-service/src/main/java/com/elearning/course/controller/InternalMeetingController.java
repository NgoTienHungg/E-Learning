package com.elearning.course.controller;

import com.elearning.course.dto.response.MeetingCourseRosterResponse;
import com.elearning.course.service.InternalMeetingService;
import elearning.common.dto.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

@RestController
@RequestMapping("/api/v1/internal/meetings")
@RequiredArgsConstructor
public class InternalMeetingController {

    private final InternalMeetingService internalMeetingService;

    @Value("${internal.service-api-key:}")
    private String internalServiceApiKey;

    @GetMapping("/courses/{courseId}/roster")
    public ApiResponse<MeetingCourseRosterResponse> getCourseRoster(
            @RequestHeader(value = "X-Internal-Api-Key", required = false) String apiKey,
            @PathVariable String courseId) {
        validateApiKey(apiKey);
        return ApiResponse.<MeetingCourseRosterResponse>builder()
                .code(HttpStatus.OK.value())
                .message("Course roster loaded")
                .data(internalMeetingService.getCourseRoster(courseId))
                .build();
    }

    @GetMapping("/students/{studentId}/courses")
    public ApiResponse<List<String>> getStudentCourses(
            @RequestHeader(value = "X-Internal-Api-Key", required = false) String apiKey,
            @PathVariable String studentId) {
        validateApiKey(apiKey);
        return ApiResponse.<List<String>>builder()
                .code(HttpStatus.OK.value())
                .message("Student courses loaded")
                .data(internalMeetingService.getStudentCourseIds(studentId))
                .build();
    }

    private void validateApiKey(String apiKey) {
        if (internalServiceApiKey.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE, "Internal service API key is not configured");
        }
        if (apiKey == null || !MessageDigest.isEqual(
                internalServiceApiKey.getBytes(StandardCharsets.UTF_8),
                apiKey.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid internal service API key");
        }
    }
}
