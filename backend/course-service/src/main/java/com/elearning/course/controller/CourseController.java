package com.elearning.course.controller;

import com.elearning.course.client.AiKnowledgeClient;
import com.elearning.course.dto.request.CourseCreationRequest;
import com.elearning.course.dto.request.CoursePublishRequest;
import com.elearning.course.dto.request.CourseUpdateRequest;
import com.elearning.course.dto.response.CourseCurriculumResponse;
import com.elearning.course.dto.response.CourseResponse;
import com.elearning.course.enums.CourseLevel;
import com.elearning.course.enums.PublishStatus;
import com.elearning.course.exception.AppException;
import com.elearning.course.exception.ErrorCode;
import com.elearning.course.security.AuthenticatedUserId;
import com.elearning.course.service.CourseService;
import elearning.common.dto.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/courses")
@RequiredArgsConstructor
public class CourseController {

    private final CourseService courseService;
    private final AiKnowledgeClient aiKnowledgeClient;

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
    public ApiResponse<CourseResponse> getCourse(
            @PathVariable String id,
            @AuthenticationPrincipal Jwt jwt) {
        String currentUserId = AuthenticatedUserId.from(jwt);
        return ApiResponse.<CourseResponse>builder()
                .code(200)
                .data(courseService.getCourseById(id, currentUserId))
                .message("Get course successfully")
                .build();
    }

    @GetMapping("/admin")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ApiResponse<List<CourseResponse>> getAdminCourses(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String querySearch,
            @RequestParam(required = false) PublishStatus status,
            @RequestParam(required = false) CourseLevel level,
            @RequestParam(required = false) Boolean isFree,
            @PageableDefault(size = 10, sort = "updatedAt", direction = Sort.Direction.DESC) Pageable pageable) {

        String keyword = (querySearch != null && !querySearch.isBlank()) ? querySearch : search;
        return courseService.getAdminCourses(pageable, keyword, status, level, isFree);
    }

    @GetMapping("/admin/{id}")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ApiResponse<CourseResponse> getAdminCourse(@PathVariable String id) {
        return ApiResponse.<CourseResponse>builder()
                .code(200)
                .data(courseService.getCourseDetailsForAdmin(id))
                .message("Get course successfully")
                .build();
    }

    /**
     * API công khai lấy danh sách / tìm kiếm khóa học cho Học viên & Khách:
     * - Chỉ trả về các khóa học đã PUBLISHED.
     */
    @GetMapping
    public ApiResponse<List<CourseResponse>> getCourses(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String querySearch,
            @RequestParam(required = false) CourseLevel level,
            @RequestParam(required = false) Boolean isFree,
            @PageableDefault(size = 10) Pageable pageable) {

        String keyword = (querySearch != null && !querySearch.isBlank()) ? querySearch : search;
        return courseService.getPublishedCourses(pageable, keyword, level, isFree);
    }

    /**
     * API riêng cho Giáo viên lấy danh sách toàn bộ khóa học do chính mình tạo (DRAFT, PUBLISHED, ARCHIVED)
     */
    @GetMapping("/teacher/my-courses")
    public ApiResponse<List<CourseResponse>> getTeacherCourses(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String querySearch,
            @RequestParam(required = false) PublishStatus status,
            @RequestParam(required = false) CourseLevel level,
            @RequestParam(required = false) Boolean isFree,
            @AuthenticationPrincipal Jwt jwt,
            @PageableDefault(size = 10) Pageable pageable) {

        String teacherId = AuthenticatedUserId.from(jwt);
        if (teacherId == null) {
            throw new AppException(ErrorCode.UNAUTHORIZED_ACTION);
        }

        String keyword = (querySearch != null && !querySearch.isBlank()) ? querySearch : search;
        return courseService.getTeacherCourses(teacherId, pageable, keyword, status, level, isFree);
    }

    @GetMapping("/{id}/curriculum")
    public ApiResponse<CourseCurriculumResponse> getCurriculum(
            @PathVariable String id,
            @AuthenticationPrincipal Jwt jwt) {
        String currentUserId = AuthenticatedUserId.from(jwt);
        return ApiResponse.<CourseCurriculumResponse>builder()
                .code(200)
                .data(courseService.getCurriculum(id, currentUserId))
                .message("Get course curriculum successfully")
                .build();
    }

    @PutMapping("/{id}")
    public ApiResponse<CourseResponse> updateCourse(
            @PathVariable String id,
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody CourseUpdateRequest request) {

        CourseResponse response = courseService.updateCourse(id, request, AuthenticatedUserId.from(jwt));
        if (response.getPublishStatus() == PublishStatus.PUBLISHED) {
            aiKnowledgeClient.syncCourse(id, jwt.getTokenValue());
        }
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
        if (request.getStatus() == PublishStatus.PUBLISHED) {
            aiKnowledgeClient.syncCourse(id, jwt.getTokenValue());
        }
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
