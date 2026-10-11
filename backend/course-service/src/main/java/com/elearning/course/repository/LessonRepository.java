package com.elearning.course.repository;

import com.elearning.course.entity.Lesson;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;

public interface LessonRepository extends JpaRepository<Lesson, String>, JpaSpecificationExecutor<Lesson> {
    List<Lesson> findByChapterIdOrderByOrderIndexAsc(String chapterId);
    Optional<Lesson> findTopByChapterIdOrderByOrderIndexDesc(String chapterId);
}
