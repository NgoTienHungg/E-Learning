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
import com.elearning.course.repository.QuizAttemptRepository;
import elearning.common.dto.ApiResponse;
import elearning.common.dto.MetaData;
import elearning.common.service.GetListPageableService;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Service
public class CourseService extends GetListPageableService<Course, CourseResponse> {

    private final CourseRepository courseRepository;
    private final CourseMapper courseMapper;
    private final ChapterMapper chapterMapper;
    private final QuizAttemptRepository quizAttemptRepository;

    public CourseService(
            CourseRepository courseRepository, CourseMapper courseMapper, ChapterMapper chapterMapper,
            QuizAttemptRepository quizAttemptRepository) {
        super(courseRepository, courseMapper);
        this.courseRepository = courseRepository;
        this.courseMapper = courseMapper;
        this.chapterMapper = chapterMapper;
        this.quizAttemptRepository = quizAttemptRepository;
    }

    @Override
    protected List<String> getSearchFields() {
        return List.of("title", "description");
    }

    /**
     * Lấy danh sách khóa học đã PUBLISHED cho học viên / khách vãng lai (có tìm
     * kiếm & filter)
     */
    public ApiResponse<List<CourseResponse>> getPublishedCourses(Pageable pageable, String querySearch,
            CourseLevel level, Boolean isFree) {
        Specification<Course> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            // 1. BẮT BUỘC: Khóa học phải ở trạng thái PUBLISHED
            predicates.add(cb.equal(root.get("publishStatus"), PublishStatus.PUBLISHED));

            // 2. Tìm kiếm theo từ khóa (title hoặc description)
            if (querySearch != null && !querySearch.trim().isEmpty()) {
                String pattern = "%" + querySearch.trim().toLowerCase() + "%";
                Predicate titleLike = cb.like(cb.lower(root.get("title")), pattern);
                Predicate descLike = cb.like(cb.lower(root.get("description")), pattern);
                predicates.add(cb.or(titleLike, descLike));
            }

            // 3. Filter theo cấp độ nếu có
            if (level != null) {
                predicates.add(cb.equal(root.get("level"), level));
            }

            // 4. Filter theo hình thức (miễn phí / trả phí) nếu có
            if (isFree != null) {
                predicates.add(cb.equal(root.get("isFree"), isFree));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<Course> page = courseRepository.findAll(spec, pageable);

        MetaData metaData = MetaData.builder()
                .currentPage(page.getNumber() + 1)
                .pageSize((long) page.getSize())
                .totalItems(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .build();

        List<CourseResponse> responses = page.getContent().stream()
                .map(courseMapper::toResponse)
                .toList();

        return ApiResponse.<List<CourseResponse>>builder()
                .code(200)
                .message("Get published courses successfully")
                .data(responses)
                .metaData(metaData)
                .build();
    }

    /**
     * Lấy danh sách khóa học của chính giáo viên (bao gồm DRAFT, PUBLISHED,
     * ARCHIVED)
     */
    public ApiResponse<List<CourseResponse>> getTeacherCourses(String teacherId, Pageable pageable, String querySearch,
            PublishStatus status) {
        Specification<Course> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            // 1. BẮT BUỘC: Chỉ lấy khóa học của giáo viên này
            predicates.add(cb.equal(root.get("teacherId"), teacherId));

            // 2. Lọc theo trạng thái nếu có
            if (status != null) {
                predicates.add(cb.equal(root.get("publishStatus"), status));
            }

            // 3. Tìm kiếm theo từ khóa
            if (querySearch != null && !querySearch.trim().isEmpty()) {
                String pattern = "%" + querySearch.trim().toLowerCase() + "%";
                Predicate titleLike = cb.like(cb.lower(root.get("title")), pattern);
                Predicate descLike = cb.like(cb.lower(root.get("description")), pattern);
                predicates.add(cb.or(titleLike, descLike));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };

        Page<Course> page = courseRepository.findAll(spec, pageable);

        MetaData metaData = MetaData.builder()
                .currentPage(page.getNumber() + 1)
                .pageSize((long) page.getSize())
                .totalItems(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .build();

        List<CourseResponse> responses = page.getContent().stream()
                .map(courseMapper::toResponse)
                .toList();

        return ApiResponse.<List<CourseResponse>>builder()
                .code(200)
                .message("Get teacher courses successfully")
                .data(responses)
                .metaData(metaData)
                .build();
    }

    @Transactional
    public CourseResponse createCourse(CourseCreationRequest request, String teacherId) {
        Course course = courseMapper.toEntity(request);
        course.setTeacherId(teacherId);

        // Validation kiểm tra khóa học trả phí / miễn phí
        if (Boolean.FALSE.equals(request.getIsFree())) {
            // Khóa học trả phí: Bắt buộc giá phải lớn hơn 0
            if (request.getPrice() == null || request.getPrice().compareTo(BigDecimal.ZERO) <= 0) {
                throw new AppException(ErrorCode.INVALID_COURSE_PRICE);
            }
            course.setIsFree(false);
            course.setPrice(request.getPrice());
        } else if (Boolean.TRUE.equals(request.getIsFree())) {
            course.setIsFree(true);
            course.setPrice(BigDecimal.ZERO);
        } else {
            // request.getIsFree() == null
            if (request.getPrice() != null && request.getPrice().compareTo(BigDecimal.ZERO) > 0) {
                course.setIsFree(false);
                course.setPrice(request.getPrice());
            } else {
                course.setIsFree(true);
                course.setPrice(BigDecimal.ZERO);
            }
        }

        if (course.getLevel() == null)
            course.setLevel(CourseLevel.BEGINNER);
        if (course.getAllowSeeking() == null)
            course.setAllowSeeking(true);

        course = courseRepository.save(course);
        return courseMapper.toResponse(course);
    }

    public CourseResponse getCourseById(String id) {
        return getCourseById(id, null);
    }

    public CourseResponse getCourseById(String id, String currentUserId) {
        Course course = courseRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.COURSE_NOT_FOUND));

        // Nếu khóa học chưa PUBLISHED, chỉ có tác giả (teacher) mới được phép xem
        if (course.getPublishStatus() != PublishStatus.PUBLISHED) {
            if (currentUserId == null || !course.getTeacherId().equals(currentUserId)) {
                throw new AppException(ErrorCode.COURSE_NOT_FOUND);
            }
        }

        return courseMapper.toResponse(course);
    }

    @Transactional(readOnly = true)
    public CourseResponse getCourseDetailsForAdmin(String id) {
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

        // Validation kiểm tra khóa học trả phí / miễn phí khi cập nhật
        Boolean isFree = request.getIsFree() != null ? request.getIsFree() : course.getIsFree();
        BigDecimal price = request.getPrice() != null ? request.getPrice() : course.getPrice();

        if (Boolean.FALSE.equals(isFree)) {
            if (price == null || price.compareTo(BigDecimal.ZERO) <= 0) {
                throw new AppException(ErrorCode.INVALID_COURSE_PRICE);
            }
            course.setIsFree(false);
            course.setPrice(price);
        } else {
            course.setIsFree(true);
            course.setPrice(BigDecimal.ZERO);
        }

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
        return getCurriculum(courseId, null);
    }

    @Transactional(readOnly = true)
    public CourseCurriculumResponse getCurriculum(String courseId, String currentUserId) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new AppException(ErrorCode.COURSE_NOT_FOUND));

        // Khóa học chưa PUBLISHED chỉ tác giả mới xem được chương trình
        if (course.getPublishStatus() != PublishStatus.PUBLISHED) {
            if (currentUserId == null || !course.getTeacherId().equals(currentUserId)) {
                throw new AppException(ErrorCode.COURSE_NOT_FOUND);
            }
        }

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

        course.getChapters().forEach(chapter -> chapter.getLessons()
                .forEach(lesson -> quizAttemptRepository.deleteByLessonId(lesson.getId())));
        courseRepository.delete(course);
    }
}
