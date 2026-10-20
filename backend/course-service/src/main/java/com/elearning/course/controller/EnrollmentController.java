package com.elearning.course.controller;

import com.elearning.course.dto.request.EnrollmentRequest;
import com.elearning.course.dto.response.CourseProgressResponse;
import com.elearning.course.dto.response.EnrollmentResponse;
import com.elearning.course.security.AuthenticatedUserId;
import com.elearning.course.service.EnrollmentService;
import elearning.common.dto.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/enrollments")
@RequiredArgsConstructor
public class EnrollmentController {

    private final EnrollmentService enrollmentService;

    @PostMapping
    public ApiResponse<EnrollmentResponse> enrollCourse(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody @Valid EnrollmentRequest request) {

        String studentId = AuthenticatedUserId.from(jwt);
        EnrollmentResponse response = enrollmentService.enrollCourse(request.getCourseId(), studentId);

        return ApiResponse.<EnrollmentResponse>builder()
                .code(200)
                .data(response)
                .message("Enrolled in course successfully")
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
