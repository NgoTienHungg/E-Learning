package com.elearning.course.controller;

import com.elearning.course.dto.request.CourseCreationRequest;
import com.elearning.course.dto.request.CoursePublishRequest;
import com.elearning.course.dto.request.CourseUpdateRequest;
import com.elearning.course.dto.response.CourseCurriculumResponse;
import com.elearning.course.dto.response.CourseResponse;
import com.elearning.course.security.AuthenticatedUserId;
import com.elearning.course.service.CourseService;
import elearning.common.dto.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/courses")
@RequiredArgsConstructor
public class CourseController {

    private final CourseService courseService;

    @PostMapping
    public ApiResponse<CourseResponse> createCourse(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody @Valid CourseCreationRequest request) {

        CourseResponse response = courseService.createCourse(request, AuthenticatedUserId.from(jwt));
        return ApiResponse.<CourseResponse>builder()
                .code(200)
                .data(response)
                .message("Course created successfully")
                .build();
    }

    @GetMapping("/{id}")
    public ApiResponse<CourseResponse> getCourse(@PathVariable String id) {
        return ApiResponse.<CourseResponse>builder()
                .code(200)
                .data(courseService.getCourseById(id))
                .message("Get course successfully")
                .build();
    }

    @GetMapping
    public ApiResponse<List<CourseResponse>> getCourses(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String querySearch,
            @PageableDefault(size = 10) Pageable pageable) {

        String keyword = (querySearch != null && !querySearch.isBlank()) ? querySearch : search;
        return courseService.getCourses(pageable, keyword);
    }

    @GetMapping("/{id}/curriculum")
    public ApiResponse<CourseCurriculumResponse> getCurriculum(@PathVariable String id) {
        return ApiResponse.<CourseCurriculumResponse>builder()
                .code(200)
                .data(courseService.getCurriculum(id))
                .message("Get course curriculum successfully")
                .build();
    }

    @PutMapping("/{id}")
    public ApiResponse<CourseResponse> updateCourse(
            @PathVariable String id,
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody CourseUpdateRequest request) {

        CourseResponse response = courseService.updateCourse(id, request, AuthenticatedUserId.from(jwt));
        return ApiResponse.<CourseResponse>builder()
                .code(200)
                .data(response)
                .message("Course updated successfully")
                .build();
    }

    @PatchMapping("/{id}/publish")
    public ApiResponse<CourseResponse> publishCourse(
            @PathVariable String id,
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody @Valid CoursePublishRequest request) {

        CourseResponse response = courseService.publishCourse(
                id, request.getStatus(), AuthenticatedUserId.from(jwt));
        return ApiResponse.<CourseResponse>builder()
                .code(200)
                .data(response)
                .message("Course status updated successfully")
                .build();
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> deleteCourse(
            @PathVariable String id,
            @AuthenticationPrincipal Jwt jwt) {

        courseService.deleteCourse(id, AuthenticatedUserId.from(jwt));
        return ApiResponse.<Void>builder()
                .code(200)
                .message("Course deleted successfully")
                .build();
    }
}
