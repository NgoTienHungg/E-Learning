package com.elearning.course.service;

import com.elearning.course.dto.request.LessonCreationRequest;
import com.elearning.course.dto.request.LessonUpdateRequest;
import com.elearning.course.dto.response.LessonResponse;
import com.elearning.course.entity.Chapter;
import com.elearning.course.entity.Lesson;
import com.elearning.course.enums.LessonType;
import com.elearning.course.enums.PublishStatus;
import com.elearning.course.enums.VideoStatus;
import com.elearning.course.exception.AppException;
import com.elearning.course.exception.ErrorCode;
import com.elearning.course.mapper.LessonMapper;
import com.elearning.course.repository.ChapterRepository;
import com.elearning.course.repository.LearningProgressRepository;
import com.elearning.course.repository.LessonRepository;
import com.elearning.course.repository.QuizAttemptRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class LessonService {

    private final LessonRepository lessonRepository;
    private final LearningProgressRepository learningProgressRepository;
    private final ChapterRepository chapterRepository;
    private final LessonMapper lessonMapper;
    private final QuizAttemptRepository quizAttemptRepository;

    @Transactional(readOnly = true)
    public String getCourseIdForChapter(String chapterId) {
        Chapter chapter = chapterRepository.findById(chapterId)
                .orElseThrow(() -> new AppException(ErrorCode.CHAPTER_NOT_FOUND));
        return chapter.getCourse().getId();
    }

    @Transactional(readOnly = true)
    public String getCourseIdForLesson(String lessonId) {
        Lesson lesson = lessonRepository.findById(lessonId)
                .orElseThrow(() -> new AppException(ErrorCode.LESSON_NOT_FOUND));
        return lesson.getChapter().getCourse().getId();
    }

    @Transactional(readOnly = true)
    public String getDocumentUrl(String lessonId) {
        Lesson lesson = lessonRepository.findById(lessonId)
                .orElseThrow(() -> new AppException(ErrorCode.LESSON_NOT_FOUND));
        return lesson.getDocumentUrl();
    }

    @Transactional(readOnly = true)
    public boolean isCoursePublished(String courseId) {
        return chapterRepository.findByCourseIdOrderByOrderIndexAsc(courseId).stream()
                .findFirst()
                .map(chapter -> chapter.getCourse().getPublishStatus() == PublishStatus.PUBLISHED)
                .orElse(false);
    }

    @Transactional
    public LessonResponse createLesson(String chapterId, LessonCreationRequest request, String teacherId) {
        Chapter chapter = chapterRepository.findById(chapterId)
                .orElseThrow(() -> new AppException(ErrorCode.CHAPTER_NOT_FOUND));

        if (!chapter.getCourse().getTeacherId().equals(teacherId)) {
            throw new AppException(ErrorCode.UNAUTHORIZED_ACTION);
        }

        Lesson lesson = lessonMapper.toEntity(request);
        lesson.setChapter(chapter);
        if (lesson.getType() == null) lesson.setType(LessonType.VIDEO);
        if (lesson.getType() == LessonType.VIDEO) {
            boolean hasVideoUrl = lesson.getVideoUrl() != null && !lesson.getVideoUrl().isBlank();
            lesson.setVideoStatus(hasVideoUrl ? VideoStatus.READY : VideoStatus.PENDING);
        }

        if (lesson.getOrderIndex() == null) {
            int nextOrder = lessonRepository.findTopByChapterIdOrderByOrderIndexDesc(chapterId)
                    .map(l -> l.getOrderIndex() + 1)
                    .orElse(1);
            lesson.setOrderIndex(nextOrder);
        }

        if (lesson.getDuration() == null) lesson.setDuration(lesson.getType() == LessonType.QUIZ ? 1800 : 0);
        if (lesson.getType() == LessonType.QUIZ && lesson.getDuration() <= 0) lesson.setDuration(1800);
        if (lesson.getQuizQuestionCount() == null) lesson.setQuizQuestionCount(10);
        if (lesson.getType() == LessonType.QUIZ
                && (lesson.getDuration() < 60 || lesson.getDuration() > 10800
                || lesson.getQuizQuestionCount() < 1 || lesson.getQuizQuestionCount() > 500)) {
            throw new AppException(ErrorCode.INVALID_DATA,
                    "Quiz cần có từ 1 đến 500 câu và thời lượng từ 1 phút đến 3 giờ.");
        }
        if (lesson.getIsPreview() == null) lesson.setIsPreview(false);

        // Mặc định ban đầu cờ của video sẽ ăn theo cờ của course chứa video đó
        if (lesson.getAllowSeeking() == null) {
            Boolean courseAllowSeeking = chapter.getCourse().getAllowSeeking();
            lesson.setAllowSeeking(courseAllowSeeking != null ? courseAllowSeeking : true);
        }

        lesson = lessonRepository.save(lesson);
        return lessonMapper.toResponse(lesson);
    }

    public LessonResponse getLessonById(String lessonId) {
        Lesson lesson = lessonRepository.findById(lessonId)
                .orElseThrow(() -> new AppException(ErrorCode.LESSON_NOT_FOUND));
        return lessonMapper.toResponse(lesson);
    }

    @Transactional
    public LessonResponse updateLesson(String lessonId, LessonUpdateRequest request, String teacherId) {
        Lesson lesson = lessonRepository.findById(lessonId)
                .orElseThrow(() -> new AppException(ErrorCode.LESSON_NOT_FOUND));

        if (!lesson.getChapter().getCourse().getTeacherId().equals(teacherId)) {
            throw new AppException(ErrorCode.UNAUTHORIZED_ACTION);
        }

        lessonMapper.updateLessonFromRequest(request, lesson);
        if (lesson.getType() == LessonType.QUIZ
                && (lesson.getDuration() == null || lesson.getDuration() < 60 || lesson.getDuration() > 10800
                || lesson.getQuizQuestionCount() == null || lesson.getQuizQuestionCount() < 1
                || lesson.getQuizQuestionCount() > 500)) {
            throw new AppException(ErrorCode.INVALID_DATA,
                    "Quiz cần có từ 1 đến 500 câu và thời lượng từ 1 phút đến 3 giờ.");
        }
        lesson = lessonRepository.save(lesson);
        return lessonMapper.toResponse(lesson);
    }

    @Transactional
    public LessonResponse reorderLesson(String lessonId, int newOrderIndex, String teacherId) {
        Lesson lesson = lessonRepository.findById(lessonId)
                .orElseThrow(() -> new AppException(ErrorCode.LESSON_NOT_FOUND));

        if (!lesson.getChapter().getCourse().getTeacherId().equals(teacherId)) {
            throw new AppException(ErrorCode.UNAUTHORIZED_ACTION);
        }

        lesson.setOrderIndex(newOrderIndex);
        lesson = lessonRepository.save(lesson);
        return lessonMapper.toResponse(lesson);
    }

    @Transactional
    public void deleteLesson(String lessonId, String teacherId) {
        Lesson lesson = lessonRepository.findById(lessonId)
                .orElseThrow(() -> new AppException(ErrorCode.LESSON_NOT_FOUND));

        if (!lesson.getChapter().getCourse().getTeacherId().equals(teacherId)) {
            throw new AppException(ErrorCode.UNAUTHORIZED_ACTION);
        }

        learningProgressRepository.deleteByLessonId(lessonId);
        quizAttemptRepository.deleteByLessonId(lessonId);
        lessonRepository.delete(lesson);
    }
}
