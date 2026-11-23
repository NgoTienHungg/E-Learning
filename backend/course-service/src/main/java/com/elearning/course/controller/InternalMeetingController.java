package com.elearning.course.controller;

import com.elearning.course.dto.response.MeetingCourseRosterResponse;
import com.elearning.course.entity.Course;
import com.elearning.course.repository.CourseRepository;
import com.elearning.course.repository.EnrollmentRepository;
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

    private final CourseRepository courseRepository;
    private final EnrollmentRepository enrollmentRepository;

    @Value("${internal.service-api-key:}")
    private String internalServiceApiKey;

    @GetMapping("/courses/{courseId}/roster")
    public ApiResponse<MeetingCourseRosterResponse> getCourseRoster(
            @RequestHeader(value = "X-Internal-Api-Key", required = false) String apiKey,
            @PathVariable String courseId) {
        validateApiKey(apiKey);
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Course not found"));
        MeetingCourseRosterResponse roster = MeetingCourseRosterResponse.builder()
                .courseId(course.getId())
                .courseTitle(course.getTitle())
                .teacherId(course.getTeacherId())
                .studentIds(enrollmentRepository.findEnrolledStudentIdsByCourseId(courseId))
                .build();
        return ApiResponse.<MeetingCourseRosterResponse>builder()
                .code(HttpStatus.OK.value())
                .message("Course roster loaded")
                .data(roster)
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
                .data(enrollmentRepository.findEnrolledCourseIdsByStudentId(studentId))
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
