package com.elearning.course.repository;

import com.elearning.course.entity.LearningProgress;
import com.elearning.course.enums.CompletionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface LearningProgressRepository extends JpaRepository<LearningProgress, String> {

    Optional<LearningProgress> findByEnrollmentIdAndLessonId(String enrollmentId, String lessonId);

    List<LearningProgress> findByEnrollmentId(String enrollmentId);

    long countByEnrollmentIdAndLessonChapterIdAndCompletionStatus(String enrollmentId, String chapterId, CompletionStatus status);

    void deleteByLessonId(String lessonId);
}
