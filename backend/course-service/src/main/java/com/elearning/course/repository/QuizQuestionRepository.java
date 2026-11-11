package com.elearning.course.repository;

import com.elearning.course.entity.QuizQuestion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface QuizQuestionRepository extends JpaRepository<QuizQuestion, String> {
    List<QuizQuestion> findByLessonIdOrderByOrderIndexAsc(String lessonId);
    Optional<QuizQuestion> findByIdAndLessonId(String id, String lessonId);
    void deleteByLessonId(String lessonId);
    Optional<QuizQuestion> findTopByLessonIdOrderByOrderIndexDesc(String lessonId);
}
