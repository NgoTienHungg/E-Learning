package com.elearning.course.service;

import com.elearning.course.dto.request.CourseReviewCreationRequest;
import com.elearning.course.dto.request.CourseReviewUpdateRequest;
import com.elearning.course.dto.response.CourseReviewResponse;
import com.elearning.course.entity.Course;
import com.elearning.course.entity.CourseReview;
import com.elearning.course.exception.AppException;
import com.elearning.course.exception.ErrorCode;
import com.elearning.course.mapper.CourseReviewMapper;
import com.elearning.course.repository.CourseRepository;
import com.elearning.course.repository.CourseReviewRepository;
import elearning.common.dto.ApiResponse;
import elearning.common.dto.MetaData;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CourseReviewService {

    private final CourseReviewRepository courseReviewRepository;
    private final CourseRepository courseRepository;
    private final CourseReviewMapper courseReviewMapper;

    @Transactional
    public CourseReviewResponse createReview(String courseId, CourseReviewCreationRequest request, String studentId) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new AppException(ErrorCode.COURSE_NOT_FOUND));

        if (courseReviewRepository.existsByCourseIdAndStudentId(courseId, studentId)) {
            throw new AppException(ErrorCode.ALREADY_REVIEWED);
        }

        CourseReview review = courseReviewMapper.toEntity(request);
        review.setCourse(course);
        review.setStudentId(studentId);

        review = courseReviewRepository.save(review);
        return courseReviewMapper.toResponse(review);
    }

    public ApiResponse<List<CourseReviewResponse>> getCourseReviews(String courseId, Pageable pageable) {
        if (!courseRepository.existsById(courseId)) {
            throw new AppException(ErrorCode.COURSE_NOT_FOUND);
        }

        Page<CourseReview> reviewPage = courseReviewRepository.findByCourseIdOrderByCreatedAtDesc(courseId, pageable);

        MetaData metaData = MetaData.builder()
                .currentPage(reviewPage.getNumber() + 1)
                .pageSize((long) reviewPage.getSize())
                .totalItems(reviewPage.getTotalElements())
                .totalPages(reviewPage.getTotalPages())
                .build();

        List<CourseReviewResponse> response = reviewPage.getContent().stream()
                .map(courseReviewMapper::toResponse)
                .toList();

        return ApiResponse.<List<CourseReviewResponse>>builder()
                .code(200)
                .message("Get course reviews successfully")
                .data(response)
                .metaData(metaData)
                .build();
    }

    @Transactional
    public CourseReviewResponse updateReview(String reviewId, CourseReviewUpdateRequest request, String studentId) {
        CourseReview review = courseReviewRepository.findById(reviewId)
                .orElseThrow(() -> new AppException(ErrorCode.REVIEW_NOT_FOUND));

        if (!review.getStudentId().equals(studentId)) {
            throw new AppException(ErrorCode.UNAUTHORIZED_ACTION);
        }

        if (request.getRating() != null) {
            review.setRating(request.getRating());
        }
        if (request.getComment() != null) {
            review.setComment(request.getComment());
        }

        review = courseReviewRepository.save(review);
        return courseReviewMapper.toResponse(review);
    }

    @Transactional
    public void deleteReview(String reviewId, String studentId) {
        CourseReview review = courseReviewRepository.findById(reviewId)
                .orElseThrow(() -> new AppException(ErrorCode.REVIEW_NOT_FOUND));

        if (!review.getStudentId().equals(studentId)) {
            throw new AppException(ErrorCode.UNAUTHORIZED_ACTION);
        }

        courseReviewRepository.delete(review);
    }
}
