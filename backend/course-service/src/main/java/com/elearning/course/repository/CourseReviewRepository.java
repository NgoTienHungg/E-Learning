package com.elearning.course.repository;

import com.elearning.course.entity.CourseReview;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;

public interface CourseReviewRepository extends JpaRepository<CourseReview, String>, JpaSpecificationExecutor<CourseReview> {
    Page<CourseReview> findByCourseIdOrderByCreatedAtDesc(String courseId, Pageable pageable);
    boolean existsByCourseIdAndStudentId(String courseId, String studentId);
    Optional<CourseReview> findByCourseIdAndStudentId(String courseId, String studentId);
}
