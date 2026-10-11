package com.elearning.course.controller;

import com.elearning.course.dto.request.CourseReviewCreationRequest;
import com.elearning.course.dto.request.CourseReviewUpdateRequest;
import com.elearning.course.dto.response.CourseReviewResponse;
import com.elearning.course.service.CourseReviewService;
import elearning.common.dto.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class CourseReviewController {

    private final CourseReviewService courseReviewService;

    @PostMapping("/courses/{courseId}/reviews")
    public ApiResponse<CourseReviewResponse> createReview(
            @PathVariable String courseId,
            @RequestHeader("X-User-Id") String studentId,
            @RequestBody @Valid CourseReviewCreationRequest request) {

        CourseReviewResponse response = courseReviewService.createReview(courseId, request, studentId);
        return ApiResponse.<CourseReviewResponse>builder()
                .code(200)
                .data(response)
                .message("Review created successfully")
                .build();
    }

    @GetMapping("/courses/{courseId}/reviews")
    public ApiResponse<List<CourseReviewResponse>> getCourseReviews(
            @PathVariable String courseId,
            @PageableDefault(size = 10) Pageable pageable) {

        return courseReviewService.getCourseReviews(courseId, pageable);
    }

    @PutMapping("/reviews/{reviewId}")
    public ApiResponse<CourseReviewResponse> updateReview(
            @PathVariable String reviewId,
            @RequestHeader("X-User-Id") String studentId,
            @RequestBody @Valid CourseReviewUpdateRequest request) {

        CourseReviewResponse response = courseReviewService.updateReview(reviewId, request, studentId);
        return ApiResponse.<CourseReviewResponse>builder()
                .code(200)
                .data(response)
                .message("Review updated successfully")
                .build();
    }

    @DeleteMapping("/reviews/{reviewId}")
    public ApiResponse<Void> deleteReview(
            @PathVariable String reviewId,
            @RequestHeader("X-User-Id") String studentId) {

        courseReviewService.deleteReview(reviewId, studentId);
        return ApiResponse.<Void>builder()
                .code(200)
                .message("Review deleted successfully")
                .build();
    }
}
