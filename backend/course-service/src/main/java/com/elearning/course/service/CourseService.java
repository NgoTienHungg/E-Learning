package com.elearning.course.service;

import com.elearning.course.dto.request.CourseCreationRequest;
import com.elearning.course.dto.request.CourseUpdateRequest;
import com.elearning.course.dto.response.ChapterResponse;
import com.elearning.course.dto.response.CourseCurriculumResponse;
import com.elearning.course.dto.response.CourseResponse;
import com.elearning.course.entity.Course;
import com.elearning.course.enums.CourseLevel;
import com.elearning.course.enums.PublishStatus;
import com.elearning.course.exception.AppException;
import com.elearning.course.exception.ErrorCode;
import com.elearning.course.mapper.ChapterMapper;
import com.elearning.course.mapper.CourseMapper;
import com.elearning.course.repository.CourseRepository;
import elearning.common.dto.ApiResponse;
import elearning.common.service.GetListPageableService;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CourseService extends GetListPageableService<Course, CourseResponse> {

    private final CourseRepository courseRepository;
    private final CourseMapper courseMapper;
    private final ChapterMapper chapterMapper;

    public CourseService(CourseRepository courseRepository, CourseMapper courseMapper, ChapterMapper chapterMapper) {
        super(courseRepository, courseMapper);
        this.courseRepository = courseRepository;
        this.courseMapper = courseMapper;
        this.chapterMapper = chapterMapper;
    }

    @Override
    protected List<String> getSearchFields() {
        return List.of("title");
    }

    public ApiResponse<List<CourseResponse>> getCourses(Pageable pageable) {
        return getList(pageable);
    }

    public ApiResponse<List<CourseResponse>> getCourses(Pageable pageable, String querySearch) {
        return getList(pageable, querySearch);
    }

    @Transactional
    public CourseResponse createCourse(CourseCreationRequest request, String teacherId) {
        Course course = courseMapper.toEntity(request);
        course.setTeacherId(teacherId);

        if (course.getIsFree() == null) course.setIsFree(false);
        if (course.getLevel() == null) course.setLevel(CourseLevel.BEGINNER);
        if (course.getAllowSeeking() == null) course.setAllowSeeking(true);

        course = courseRepository.save(course);
        return courseMapper.toResponse(course);
    }

    public CourseResponse getCourseById(String id) {
        Course course = courseRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.COURSE_NOT_FOUND));
        return courseMapper.toResponse(course);
    }

    @Transactional
    public CourseResponse updateCourse(String id, CourseUpdateRequest request, String teacherId) {
        Course course = courseRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.COURSE_NOT_FOUND));

        if (!course.getTeacherId().equals(teacherId)) {
            throw new AppException(ErrorCode.UNAUTHORIZED_ACTION);
        }

        courseMapper.updateCourseFromRequest(request, course);

        course = courseRepository.save(course);
        return courseMapper.toResponse(course);
    }

    @Transactional
    public CourseResponse publishCourse(String id, PublishStatus status, String teacherId) {
        Course course = courseRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.COURSE_NOT_FOUND));

        if (!course.getTeacherId().equals(teacherId)) {
            throw new AppException(ErrorCode.UNAUTHORIZED_ACTION);
        }

        if (status == PublishStatus.PUBLISHED) {
            if (course.getChapters() == null || course.getChapters().isEmpty()) {
                throw new AppException(ErrorCode.CANNOT_PUBLISH_EMPTY_COURSE);
            }
            boolean hasEmptyChapter = course.getChapters().stream()
                    .anyMatch(chapter -> chapter.getLessons() == null || chapter.getLessons().isEmpty());
            if (hasEmptyChapter) {
                throw new AppException(ErrorCode.CANNOT_PUBLISH_EMPTY_COURSE);
            }
        }

        course.setPublishStatus(status);
        course = courseRepository.save(course);
        return courseMapper.toResponse(course);
    }

    @Transactional(readOnly = true)
    public CourseCurriculumResponse getCurriculum(String courseId) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new AppException(ErrorCode.COURSE_NOT_FOUND));

        List<ChapterResponse> chapterResponses = course.getChapters().stream()
                .map(chapterMapper::toResponse)
                .toList();

        return CourseCurriculumResponse.builder()
                .id(course.getId())
                .title(course.getTitle())
                .teacherId(course.getTeacherId())
                .chapters(chapterResponses)
                .build();
    }

    @Transactional
    public void deleteCourse(String id, String teacherId) {
        Course course = courseRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.COURSE_NOT_FOUND));

        if (!course.getTeacherId().equals(teacherId)) {
            throw new AppException(ErrorCode.UNAUTHORIZED_ACTION);
        }

        courseRepository.delete(course);
    }
}
