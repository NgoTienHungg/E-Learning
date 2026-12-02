package com.elearning.course.repository;

import com.elearning.course.entity.Enrollment;
import com.elearning.course.enums.EnrollmentStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface EnrollmentRepository extends JpaRepository<Enrollment, String> {

    Optional<Enrollment> findByStudentIdAndCourseId(String studentId, String courseId);

    boolean existsByStudentIdAndCourseId(String studentId, String courseId);

    Page<Enrollment> findByStudentId(String studentId, Pageable pageable);

    List<Enrollment> findByStudentId(String studentId);

    Page<Enrollment> findByCourse_IdAndEnrollmentStatusNot(
            String courseId, EnrollmentStatus enrollmentStatus, Pageable pageable);

    @Query("select e.studentId from Enrollment e where e.course.id = :courseId and e.enrollmentStatus <> com.elearning.course.enums.EnrollmentStatus.CANCELLED")
    List<String> findEnrolledStudentIdsByCourseId(@Param("courseId") String courseId);

    @Query("select e.course.id from Enrollment e where e.studentId = :studentId and e.enrollmentStatus <> com.elearning.course.enums.EnrollmentStatus.CANCELLED")
    List<String> findEnrolledCourseIdsByStudentId(@Param("studentId") String studentId);
}
