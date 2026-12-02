package com.elearning.course.controller;

import com.elearning.course.dto.request.EnrollmentRequest;
import com.elearning.course.dto.request.PaidEnrollmentRequest;
import com.elearning.course.dto.response.CourseProgressResponse;
import com.elearning.course.dto.response.EnrollmentResponse;
import com.elearning.course.security.AuthenticatedUserId;
import com.elearning.course.service.EnrollmentService;
import elearning.common.dto.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@RestController
@RequestMapping("/api/v1/enrollments")
@RequiredArgsConstructor
public class EnrollmentController {
    private static final int MAX_STUDENT_PAGE_SIZE = 100;

    private final EnrollmentService enrollmentService;

    @Value("${internal.service-api-key:}")
    private String internalServiceApiKey;

    @PostMapping
    public ApiResponse<EnrollmentResponse> enrollCourse(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody @Valid EnrollmentRequest request) {

        requireLearner(jwt);
        String studentId = AuthenticatedUserId.from(jwt);
        EnrollmentResponse response = enrollmentService.enrollCourse(request.getCourseId(), studentId);

        return ApiResponse.<EnrollmentResponse>builder()
                .code(200)
                .data(response)
                .message("Enrolled in course successfully")
                .build();
    }

    private void requireLearner(Jwt jwt) {
        String scope = jwt == null ? null : jwt.getClaimAsString("scope");
        if (!"ROLE_USER".equals(scope) && !"ROLE_STUDENT".equals(scope)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only learners can enroll in courses");
        }
    }

    private void requireTeacher(Jwt jwt) {
        String scope = jwt == null ? null : jwt.getClaimAsString("scope");
        if (!"ROLE_TEACHER".equals(scope)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only teachers can view course students");
        }
    }

    @PostMapping("/paid")
    public ApiResponse<Void> enrollPaidCourse(
            @RequestHeader(value = "X-Internal-Api-Key", required = false) String apiKey,
            @RequestBody @Valid PaidEnrollmentRequest request) {
        if (internalServiceApiKey.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE, "Internal service API key is not configured");
        }
        if (apiKey == null || !MessageDigest.isEqual(
                internalServiceApiKey.getBytes(StandardCharsets.UTF_8),
                apiKey.getBytes(StandardCharsets.UTF_8))) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid internal service API key");
        }

        enrollmentService.enrollPaidCourse(request.getCourseId(), request.getStudentId());
        return ApiResponse.<Void>builder()
                .code(HttpStatus.OK.value())
                .message("Enrolled in paid course successfully")
                .build();
    }

    @GetMapping("/my-courses")
    public ApiResponse<Page<EnrollmentResponse>> getMyEnrollments(
            @AuthenticationPrincipal Jwt jwt,
            @PageableDefault(size = 10) Pageable pageable) {

        String studentId = AuthenticatedUserId.from(jwt);
        Page<EnrollmentResponse> response = enrollmentService.getMyEnrollments(studentId, pageable);

        return ApiResponse.<Page<EnrollmentResponse>>builder()
                .code(200)
                .data(response)
                .message("Get enrolled courses successfully")
                .build();
    }

    @GetMapping("/courses/{courseId}/students")
    public ApiResponse<Page<EnrollmentResponse>> getCourseEnrollments(
            @PathVariable String courseId,
            @AuthenticationPrincipal Jwt jwt,
            @PageableDefault(size = 10, sort = "enrolledAt", direction = Sort.Direction.DESC)
            Pageable pageable) {
        requireTeacher(jwt);
        Pageable boundedPageable = PageRequest.of(
                pageable.getPageNumber(),
                Math.min(pageable.getPageSize(), MAX_STUDENT_PAGE_SIZE),
                pageable.getSort());
        Page<EnrollmentResponse> response = enrollmentService.getCourseEnrollments(
                courseId, AuthenticatedUserId.from(jwt), boundedPageable);

        return ApiResponse.<Page<EnrollmentResponse>>builder()
                .code(200)
                .data(response)
                .message("Get course enrollments successfully")
                .build();
    }

    @GetMapping("/courses/{courseId}/progress")
    public ApiResponse<CourseProgressResponse> getCourseProgress(
            @PathVariable String courseId,
            @AuthenticationPrincipal Jwt jwt) {

        String studentId = AuthenticatedUserId.from(jwt);
        CourseProgressResponse response = enrollmentService.getCourseProgress(courseId, studentId);

        return ApiResponse.<CourseProgressResponse>builder()
                .code(200)
                .data(response)
                .message("Get course progress successfully")
                .build();
    }

    @PostMapping("/lessons/{lessonId}/complete")
    public ApiResponse<CourseProgressResponse> completeLesson(
            @PathVariable String lessonId,
            @AuthenticationPrincipal Jwt jwt) {

        String studentId = AuthenticatedUserId.from(jwt);
        CourseProgressResponse response = enrollmentService.completeLesson(lessonId, studentId);

        return ApiResponse.<CourseProgressResponse>builder()
                .code(200)
                .data(response)
                .message("Lesson completed successfully and progress updated")
                .build();
    }
}
