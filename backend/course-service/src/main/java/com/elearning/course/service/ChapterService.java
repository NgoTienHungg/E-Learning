package com.elearning.course.service;

import com.elearning.course.dto.request.ChapterCreationRequest;
import com.elearning.course.dto.request.ChapterUpdateRequest;
import com.elearning.course.dto.response.ChapterResponse;
import com.elearning.course.entity.Chapter;
import com.elearning.course.entity.Course;
import com.elearning.course.exception.AppException;
import com.elearning.course.exception.ErrorCode;
import com.elearning.course.mapper.ChapterMapper;
import com.elearning.course.repository.ChapterRepository;
import com.elearning.course.repository.CourseRepository;
import com.elearning.course.repository.LearningProgressRepository;
import com.elearning.course.repository.QuizAttemptRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ChapterService {

    private final ChapterRepository chapterRepository;
    private final CourseRepository courseRepository;
    private final LearningProgressRepository learningProgressRepository;
    private final ChapterMapper chapterMapper;
    private final QuizAttemptRepository quizAttemptRepository;

    @Transactional
    public ChapterResponse createChapter(String courseId, ChapterCreationRequest request, String teacherId) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new AppException(ErrorCode.COURSE_NOT_FOUND));

        if (!course.getTeacherId().equals(teacherId)) {
            throw new AppException(ErrorCode.UNAUTHORIZED_ACTION);
        }

        Chapter chapter = chapterMapper.toEntity(request);
        chapter.setCourse(course);

        if (chapter.getOrderIndex() == null) {
            int nextOrder = chapterRepository.findTopByCourseIdOrderByOrderIndexDesc(courseId)
                    .map(c -> c.getOrderIndex() + 1)
                    .orElse(1);
            chapter.setOrderIndex(nextOrder);
        }

        chapter = chapterRepository.save(chapter);
        return chapterMapper.toResponse(chapter);
    }

    @Transactional
    public ChapterResponse updateChapter(String chapterId, ChapterUpdateRequest request, String teacherId) {
        Chapter chapter = chapterRepository.findById(chapterId)
                .orElseThrow(() -> new AppException(ErrorCode.CHAPTER_NOT_FOUND));

        if (!chapter.getCourse().getTeacherId().equals(teacherId)) {
            throw new AppException(ErrorCode.UNAUTHORIZED_ACTION);
        }

        chapterMapper.updateChapterFromRequest(request, chapter);
        chapter = chapterRepository.save(chapter);
        return chapterMapper.toResponse(chapter);
    }

    @Transactional
    public ChapterResponse reorderChapter(String chapterId, int newOrderIndex, String teacherId) {
        Chapter chapter = chapterRepository.findById(chapterId)
                .orElseThrow(() -> new AppException(ErrorCode.CHAPTER_NOT_FOUND));

        if (!chapter.getCourse().getTeacherId().equals(teacherId)) {
            throw new AppException(ErrorCode.UNAUTHORIZED_ACTION);
        }

        chapter.setOrderIndex(newOrderIndex);
        chapter = chapterRepository.save(chapter);
        return chapterMapper.toResponse(chapter);
    }

    @Transactional
    public void deleteChapter(String chapterId, String teacherId) {
        Chapter chapter = chapterRepository.findById(chapterId)
                .orElseThrow(() -> new AppException(ErrorCode.CHAPTER_NOT_FOUND));

        if (!chapter.getCourse().getTeacherId().equals(teacherId)) {
            throw new AppException(ErrorCode.UNAUTHORIZED_ACTION);
        }

        chapter.getLessons().forEach(lesson -> {
            learningProgressRepository.deleteByLessonId(lesson.getId());
            quizAttemptRepository.deleteByLessonId(lesson.getId());
        });
        chapterRepository.delete(chapter);
    }
}
