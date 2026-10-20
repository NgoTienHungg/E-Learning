package com.elearning.course.repository;

import com.elearning.course.entity.ChapterProgress;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ChapterProgressRepository extends JpaRepository<ChapterProgress, String> {

    Optional<ChapterProgress> findByEnrollmentIdAndChapterId(String enrollmentId, String chapterId);

    List<ChapterProgress> findByEnrollmentId(String enrollmentId);
}
