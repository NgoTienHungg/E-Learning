package com.elearning.course.service;

import com.elearning.course.client.StudentProfileClient;
import com.elearning.course.dto.response.ChapterProgressResponse;
import com.elearning.course.dto.response.CourseProgressResponse;
import com.elearning.course.dto.response.EnrollmentResponse;
import com.elearning.course.dto.response.LearningProgressResponse;
import com.elearning.course.dto.response.StudentNameResponse;
import com.elearning.course.entity.*;
import com.elearning.course.enums.CompletionStatus;
import com.elearning.course.enums.EnrollmentStatus;
import com.elearning.course.enums.PublishStatus;
import com.elearning.course.exception.AppException;
import com.elearning.course.exception.ErrorCode;
import com.elearning.course.mapper.EnrollmentMapper;
import com.elearning.course.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class EnrollmentService {

    private final EnrollmentRepository enrollmentRepository;
    private final ChapterProgressRepository chapterProgressRepository;
    private final LearningProgressRepository learningProgressRepository;
    private final CourseRepository courseRepository;
    private final LessonRepository lessonRepository;
    private final EnrollmentMapper enrollmentMapper;
    private final StudentProfileClient studentProfileClient;

    @Value("${internal.service-api-key:}")
    private String internalServiceApiKey;

    @Transactional(rollbackFor = Exception.class)
    public EnrollmentResponse enrollCourse(String courseId, String studentId) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new AppException(ErrorCode.COURSE_NOT_FOUND));

        if (course.getPublishStatus() != PublishStatus.PUBLISHED) {
            throw new AppException(ErrorCode.COURSE_NOT_PUBLISHED);
        }
        if (!Boolean.TRUE.equals(course.getIsFree())) {
            throw new AppException(ErrorCode.PAYMENT_REQUIRED);
        }
        if (enrollmentRepository.existsByStudentIdAndCourseId(studentId, courseId)) {
            throw new AppException(ErrorCode.ALREADY_ENROLLED);
        }

        Enrollment enrollment = createEnrollment(course, studentId);
        return enrollmentMapper.toResponse(enrollment);
    }

    @Transactional(rollbackFor = Exception.class)
    public Enrollment enrollPaidCourse(String courseId, String studentId) {
        Optional<Enrollment> existingEnrollment =
                enrollmentRepository.findByStudentIdAndCourseId(studentId, courseId);
        if (existingEnrollment.isPresent()) {
            return existingEnrollment.get();
        }

        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new AppException(ErrorCode.COURSE_NOT_FOUND));
        if (course.getPublishStatus() != PublishStatus.PUBLISHED) {
            throw new AppException(ErrorCode.COURSE_NOT_PUBLISHED);
        }
        return createEnrollment(course, studentId);
    }

    private Enrollment createEnrollment(Course course, String studentId) {
        Enrollment enrollment = enrollmentRepository.save(Enrollment.builder()
                .studentId(studentId)
                .course(course)
                .progressPercentage(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP))
                .enrollmentStatus(EnrollmentStatus.ACTIVE)
                .build());
        if (course.getChapters() != null) {
            for (Chapter chapter : course.getChapters()) {
                chapterProgressRepository.save(ChapterProgress.builder()
                        .enrollment(enrollment)
                        .chapter(chapter)
                        .progressPercentage(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP))
                        .isCompleted(false)
                        .build());
                if (chapter.getLessons() != null) {
                    for (Lesson lesson : chapter.getLessons()) {
                        learningProgressRepository.save(LearningProgress.builder()
                                .enrollment(enrollment)
                                .lesson(lesson)
                                .completionStatus(CompletionStatus.IN_PROGRESS)
                                .build());
                    }
                }
            }
        }
        return enrollment;
    }

    public Page<EnrollmentResponse> getMyEnrollments(String studentId, Pageable pageable) {
        return enrollmentRepository.findByStudentId(studentId, pageable)
                .map(enrollmentMapper::toResponse);
    }

    @Transactional(readOnly = true)
    public Page<EnrollmentResponse> getCourseEnrollments(
            String courseId, String teacherId, Pageable pageable) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new AppException(ErrorCode.COURSE_NOT_FOUND));
        if (teacherId == null || !teacherId.equals(course.getTeacherId())) {
            throw new AppException(ErrorCode.UNAUTHORIZED_ACTION);
        }

        Page<EnrollmentResponse> enrollments = enrollmentRepository.findByCourse_IdAndEnrollmentStatusNot(
                        courseId, EnrollmentStatus.CANCELLED, pageable)
                .map(enrollmentMapper::toResponse);
        if (enrollments.isEmpty()) {
            return enrollments;
        }

        List<String> studentIds = enrollments.getContent().stream()
                .map(EnrollmentResponse::getStudentId)
                .distinct()
                .toList();
        var profiles = studentProfileClient.getStudentNames(internalServiceApiKey, studentIds).getData();
        if (profiles == null) {
            throw new IllegalStateException("Auth service returned no student profiles");
        }
        Map<String, String> studentNames = profiles.stream()
                .collect(Collectors.toMap(
                        StudentNameResponse::getId,
                        StudentNameResponse::getFullName,
                        (first, ignored) -> first));
        return enrollments.map(enrollment -> {
            enrollment.setStudentName(studentNames.getOrDefault(
                    enrollment.getStudentId(), "Hồ sơ học viên không khả dụng"));
            return enrollment;
        });
    }

    @Transactional(readOnly = true)
    public CourseProgressResponse getCourseProgress(String courseId, String studentId) {
        Enrollment enrollment = enrollmentRepository.findByStudentIdAndCourseId(studentId, courseId)
                .orElse(null);
        Course course = enrollment != null
                ? enrollment.getCourse()
                : courseRepository.findById(courseId)
                        .orElseThrow(() -> new AppException(ErrorCode.COURSE_NOT_FOUND));
        boolean ownerPreview = enrollment == null && studentId.equals(course.getTeacherId());
        if (enrollment == null && !ownerPreview) {
            throw new AppException(ErrorCode.NOT_ENROLLED);
        }

        List<ChapterProgress> chapterProgressList = enrollment != null
                ? chapterProgressRepository.findByEnrollmentId(enrollment.getId())
                : List.of();
        Map<String, ChapterProgress> chapterProgressMap = chapterProgressList.stream()
                .collect(Collectors.toMap(cp -> cp.getChapter().getId(), Function.identity(), (a, b) -> a));

        List<LearningProgress> learningProgressList = enrollment != null
                ? learningProgressRepository.findByEnrollmentId(enrollment.getId())
                : List.of();
        Map<String, LearningProgress> learningProgressMap = learningProgressList.stream()
                .collect(Collectors.toMap(lp -> lp.getLesson().getId(), Function.identity(), (a, b) -> a));

        List<ChapterProgressResponse> chapterResponses = new ArrayList<>();
        if (course.getChapters() != null) {
            for (Chapter chapter : course.getChapters()) {
                ChapterProgress cp = chapterProgressMap.get(chapter.getId());

                List<LearningProgressResponse> lessonResponses = new ArrayList<>();
                if (chapter.getLessons() != null) {
                    for (Lesson lesson : chapter.getLessons()) {
                        if (!ownerPreview && !lesson.isVideoReady()) {
                            continue;
                        }
                        LearningProgress lp = learningProgressMap.get(lesson.getId());

                        lessonResponses.add(LearningProgressResponse.builder()
                                .id(lp != null ? lp.getId() : null)
                                .lessonId(lesson.getId())
                                .lessonTitle(lesson.getTitle())
                                .orderIndex(lesson.getOrderIndex())
                                .type(lesson.getType())
                                .videoUrl(lesson.getVideoUrl())
                                .videoStatus(lesson.getVideoStatus())
                                .documentUrl(lesson.getDocumentUrl())
                                .duration(lesson.getDuration())
                                .quizQuestionCount(lesson.getQuizQuestionCount())
                                .isPreview(lesson.getIsPreview())
                                .allowSeeking(lesson.getAllowSeeking())
                                .completionStatus(lp != null ? lp.getCompletionStatus() : CompletionStatus.IN_PROGRESS)
                                .completedAt(lp != null ? lp.getCompletedAt() : null)
                                .build());
                    }
                }

                chapterResponses.add(ChapterProgressResponse.builder()
                        .id(cp != null ? cp.getId() : null)
                        .chapterId(chapter.getId())
                        .chapterTitle(chapter.getTitle())
                        .orderIndex(chapter.getOrderIndex())
                        .progressPercentage(cp != null ? cp.getProgressPercentage() : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP))
                        .isCompleted(cp != null ? cp.getIsCompleted() : false)
                        .updatedAt(cp != null ? cp.getUpdatedAt() : null)
                        .lessons(lessonResponses)
                        .build());
            }
        }

        return CourseProgressResponse.builder()
                .enrollmentId(enrollment != null ? enrollment.getId() : null)
                .studentId(studentId)
                .courseId(course.getId())
                .courseTitle(course.getTitle())
                .allowSeeking(course.getAllowSeeking())
                .progressPercentage(enrollment != null ? enrollment.getProgressPercentage()
                        : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP))
                .enrollmentStatus(enrollment != null ? enrollment.getEnrollmentStatus() : EnrollmentStatus.ACTIVE)
                .enrolledAt(enrollment != null ? enrollment.getEnrolledAt() : null)
                .updatedAt(enrollment != null ? enrollment.getUpdatedAt() : null)
                .chapters(chapterResponses)
                .build();
    }

    @Transactional
    public CourseProgressResponse completeLesson(String lessonId, String studentId) {
        Lesson lesson = lessonRepository.findById(lessonId)
                .orElseThrow(() -> new AppException(ErrorCode.LESSON_NOT_FOUND));
        if (lesson.getType() == com.elearning.course.enums.LessonType.QUIZ) {
            throw new AppException(ErrorCode.INVALID_DATA, "Quiz phải được hoàn thành bằng cách nộp câu trả lời.");
        }
        return updateLessonProgress(lesson, studentId);
    }

    @Transactional
    public CourseProgressResponse completeQuiz(String lessonId, String studentId) {
        Lesson lesson = lessonRepository.findById(lessonId)
                .orElseThrow(() -> new AppException(ErrorCode.LESSON_NOT_FOUND));
        if (lesson.getType() != com.elearning.course.enums.LessonType.QUIZ) {
            throw new AppException(ErrorCode.INVALID_DATA, "Bài học này không phải quiz.");
        }
        return updateLessonProgress(lesson, studentId);
    }

    private CourseProgressResponse updateLessonProgress(Lesson lesson, String studentId) {
        Chapter chapter = lesson.getChapter();
        Course course = chapter.getCourse();

        Enrollment enrollment = enrollmentRepository.findByStudentIdAndCourseId(studentId, course.getId())
                .orElseThrow(() -> new AppException(ErrorCode.NOT_ENROLLED));

        // 1. Cập nhật LearningProgress cho bài học
        LearningProgress learningProgress = learningProgressRepository
                .findByEnrollmentIdAndLessonId(enrollment.getId(), lesson.getId())
                .orElseGet(() -> LearningProgress.builder()
                        .enrollment(enrollment)
                        .lesson(lesson)
                        .build());

        learningProgress.setCompletionStatus(CompletionStatus.COMPLETED);
        learningProgress.setCompletedAt(LocalDateTime.now());
        learningProgressRepository.save(learningProgress);

        // 2. Tính lại % tiến độ của Chapter (Chỉ tính các bài học đã sẵn sàng hiển thị)
        long totalLessonsInChapter = chapter.getLessons() != null
                ? chapter.getLessons().stream().filter(Lesson::isVideoReady).count()
                : 0;
        long completedLessonsInChapter = learningProgressRepository
                .countByEnrollmentIdAndLessonChapterIdAndCompletionStatus(
                        enrollment.getId(), chapter.getId(), CompletionStatus.COMPLETED);

        BigDecimal chapterProgressPercentage = BigDecimal.ZERO;
        if (totalLessonsInChapter > 0) {
            chapterProgressPercentage = BigDecimal.valueOf((completedLessonsInChapter * 100.0) / totalLessonsInChapter)
                    .setScale(2, RoundingMode.HALF_UP);
        }

        boolean isChapterCompleted = chapterProgressPercentage.compareTo(BigDecimal.valueOf(100)) >= 0;
        if (isChapterCompleted) {
            chapterProgressPercentage = BigDecimal.valueOf(100).setScale(2, RoundingMode.HALF_UP);
        }

        ChapterProgress chapterProgress = chapterProgressRepository
                .findByEnrollmentIdAndChapterId(enrollment.getId(), chapter.getId())
                .orElseGet(() -> ChapterProgress.builder()
                        .enrollment(enrollment)
                        .chapter(chapter)
                        .build());

        chapterProgress.setProgressPercentage(chapterProgressPercentage);
        chapterProgress.setIsCompleted(isChapterCompleted);
        chapterProgressRepository.save(chapterProgress);

        // 3. Tính lại % tiến độ của Course (Course chia đều cho các chapter)
        List<Chapter> chapters = course.getChapters();
        int totalChapters = chapters != null ? chapters.size() : 0;

        BigDecimal totalChapterProgressSum = BigDecimal.ZERO;
        if (totalChapters > 0) {
            List<ChapterProgress> allChapterProgresses = chapterProgressRepository.findByEnrollmentId(enrollment.getId());
            Map<String, BigDecimal> progressMap = allChapterProgresses.stream()
                    .collect(Collectors.toMap(cp -> cp.getChapter().getId(), ChapterProgress::getProgressPercentage, (a, b) -> a));

            for (Chapter ch : chapters) {
                BigDecimal p = progressMap.getOrDefault(ch.getId(), BigDecimal.ZERO);
                totalChapterProgressSum = totalChapterProgressSum.add(p);
            }
        }

        BigDecimal courseProgressPercentage = BigDecimal.ZERO;
        if (totalChapters > 0) {
            courseProgressPercentage = totalChapterProgressSum.divide(BigDecimal.valueOf(totalChapters), 2, RoundingMode.HALF_UP);
        }

        if (courseProgressPercentage.compareTo(BigDecimal.valueOf(100)) >= 0) {
            courseProgressPercentage = BigDecimal.valueOf(100).setScale(2, RoundingMode.HALF_UP);
            enrollment.setEnrollmentStatus(EnrollmentStatus.COMPLETED);
        }

        enrollment.setProgressPercentage(courseProgressPercentage);
        enrollmentRepository.save(enrollment);

        // Trả về toàn bộ cây tiến độ mới nhất
        return getCourseProgress(course.getId(), studentId);
    }
}
