package com.elearning.course.repository;

import com.elearning.course.entity.QuizAttempt;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface QuizAttemptRepository extends JpaRepository<QuizAttempt, String> {
    void deleteByLessonId(String lessonId);

    List<QuizAttempt> findTop20ByLessonIdAndStudentIdAndSubmittedAtIsNotNullOrderBySubmittedAtDesc(
            String lessonId, String studentId);
    Optional<QuizAttempt> findByIdAndStudentIdAndLessonId(String id, String studentId, String lessonId);
}
