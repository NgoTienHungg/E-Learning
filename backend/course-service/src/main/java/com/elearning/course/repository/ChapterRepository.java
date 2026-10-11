package com.elearning.course.repository;

import com.elearning.course.entity.Chapter;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;

public interface ChapterRepository extends JpaRepository<Chapter, String>, JpaSpecificationExecutor<Chapter> {
    List<Chapter> findByCourseIdOrderByOrderIndexAsc(String courseId);
    Optional<Chapter> findTopByCourseIdOrderByOrderIndexDesc(String courseId);
}
