package com.elearning.ai_service.tool;

import com.elearning.ai_service.client.CourseServiceClient;
import com.elearning.ai_service.dto.client.*;
import com.elearning.ai_service.service.RagRetrievalService;
import elearning.common.dto.ApiResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class CourseTools {

    private final CourseServiceClient courseServiceClient;
    private final RagRetrievalService ragRetrievalService;

    @Tool(name = "search_learning_materials", description = "Tìm kiếm và trích xuất nội dung bài giảng, tài liệu PDF chuyên sâu trong một khóa học cụ thể mà học viên đã ghi danh.")
    public String searchLearningMaterials(
            @ToolParam(description = "ID của khóa học cần tra cứu tài liệu bài giảng", required = true) String courseId,
            @ToolParam(description = "Nội dung câu hỏi hoặc từ khóa kiến thức cần tìm trong tài liệu bài giảng", required = true) String query
    ) {
        log.info("Tool search_learning_materials called for courseId={}, query='{}'", courseId, query);
        try {
            return ragRetrievalService.retrieveContext(courseId, query);
        } catch (Exception e) {
            log.error("Lỗi khi tìm kiếm tài liệu học tập qua RAG: {}", e.getMessage());
            return "Không thể tra cứu tài liệu bài giảng của khóa học lúc này. Vui lòng đảm bảo bạn đã ghi danh khóa học hoặc thử lại sau.";
        }
    }

    @Tool(name = "search_courses", description = "Tìm kiếm các khóa học đã xuất bản trên hệ thống Zenki E-Learning theo từ khóa, cấp độ (BEGINNER, INTERMEDIATE, ADVANCED) hoặc miễn phí/có phí.")
    public String searchCourses(
            @ToolParam(description = "Từ khóa tìm kiếm khóa học (ví dụ: Java, Spring Boot, React, Python...)", required = false) String keyword,
            @ToolParam(description = "Cấp độ khóa học: BEGINNER, INTERMEDIATE, hoặc ADVANCED", required = false) String level,
            @ToolParam(description = "True nếu chỉ tìm khóa học miễn phí, False nếu chỉ tìm khóa học trả phí", required = false) Boolean isFree
    ) {
        log.info("Tool search_courses called with keyword='{}', level='{}', isFree={}", keyword, level, isFree);
        try {
            ApiResponse<List<CourseClientDto>> response = courseServiceClient.getCourses(
                    keyword, keyword, level, isFree, 0, 10
            );

            if (response == null || response.getData() == null || response.getData().isEmpty()) {
                return "Hiện tại không tìm thấy khóa học nào phù hợp với yêu cầu của bạn trên nền tảng Zenki E-Learning.";
            }

            StringBuilder sb = new StringBuilder();
            sb.append(String.format("Tìm thấy %d khóa học phù hợp trên Zenki E-Learning:\n\n", response.getData().size()));

            for (int i = 0; i < response.getData().size(); i++) {
                CourseClientDto course = response.getData().get(i);
                sb.append(String.format("%d. **%s**\n", i + 1, course.getTitle()));
                sb.append(String.format("   - ID: `%s`\n", course.getId()));
                sb.append(String.format("   - Cấp độ: %s\n", course.getLevel() != null ? course.getLevel() : "Chưa xác định"));
                String priceStr = Boolean.TRUE.equals(course.getIsFree()) || (course.getPrice() != null && course.getPrice().compareTo(BigDecimal.ZERO) == 0)
                        ? "Miễn phí"
                        : (course.getPrice() != null ? String.format("%,.0f VNĐ", course.getPrice()) : "Liên hệ");
                sb.append(String.format("   - Học phí: %s\n", priceStr));
                if (course.getDescription() != null && !course.getDescription().isBlank()) {
                    sb.append(String.format("   - Mô tả ngắn: %s\n", course.getDescription()));
                }
                sb.append(String.format("   - Đường dẫn: `/courses/%s`\n\n", course.getId()));
            }

            return sb.toString();

        } catch (Exception e) {
            log.error("Lỗi khi gọi course-service từ search_courses: {}", e.getMessage());
            return "Tạm thời không thể kết nối tới dịch vụ khóa học để tìm kiếm. Vui lòng thử lại sau ít phút.";
        }
    }

    @Tool(name = "get_course_detail", description = "Lấy thông tin chi tiết một khóa học cụ thể bao gồm mô tả, cấp độ, giá và cây chương trình học (danh sách các chương và tên các bài học).")
    public String getCourseDetail(
            @ToolParam(description = "ID của khóa học cần tra cứu thông tin chi tiết", required = true) String courseId
    ) {
        log.info("Tool get_course_detail called for courseId={}", courseId);
        if (courseId == null || courseId.isBlank()) {
            return "Vui lòng cung cấp ID của khóa học cần xem chi tiết.";
        }

        try {
            ApiResponse<CourseClientDto> courseResp = courseServiceClient.getCourseById(courseId.trim());
            if (courseResp == null || courseResp.getData() == null) {
                return String.format("Không tìm thấy thông tin khóa học với ID: `%s` trên hệ thống.", courseId);
            }

            CourseClientDto course = courseResp.getData();
            StringBuilder sb = new StringBuilder();
            sb.append(String.format("### Chi tiết khóa học: %s\n", course.getTitle()));
            sb.append(String.format("- **ID:** `%s`\n", course.getId()));
            sb.append(String.format("- **Cấp độ:** %s\n", course.getLevel() != null ? course.getLevel() : "Chưa xác định"));
            String priceStr = Boolean.TRUE.equals(course.getIsFree()) || (course.getPrice() != null && course.getPrice().compareTo(BigDecimal.ZERO) == 0)
                    ? "Miễn phí"
                    : (course.getPrice() != null ? String.format("%,.0f VNĐ", course.getPrice()) : "Liên hệ");
            sb.append(String.format("- **Học phí:** %s\n", priceStr));
            if (course.getDescription() != null && !course.getDescription().isBlank()) {
                sb.append(String.format("- **Mô tả:** %s\n", course.getDescription()));
            }
            sb.append(String.format("- **Đường dẫn xem khóa học:** `/courses/%s`\n\n", course.getId()));

            // Lấy thêm chương trình học (Curriculum)
            try {
                ApiResponse<CourseCurriculumClientDto> currResp = courseServiceClient.getCurriculum(courseId.trim());
                if (currResp != null && currResp.getData() != null && currResp.getData().getChapters() != null) {
                    sb.append("#### Nội dung chương trình học:\n");
                    List<ChapterClientDto> chapters = currResp.getData().getChapters();
                    if (chapters.isEmpty()) {
                        sb.append("Khóa học hiện chưa cập nhật danh sách chương bài giảng.\n");
                    } else {
                        for (int i = 0; i < chapters.size(); i++) {
                            ChapterClientDto chapter = chapters.get(i);
                            sb.append(String.format("**Chương %d: %s**\n", i + 1, chapter.getTitle()));
                            if (chapter.getLessons() != null && !chapter.getLessons().isEmpty()) {
                                for (int j = 0; j < chapter.getLessons().size(); j++) {
                                    LessonClientDto lesson = chapter.getLessons().get(j);
                                    String duration = (lesson.getDuration() != null && lesson.getDuration() > 0)
                                            ? String.format(" (%d phút)", lesson.getDuration() / 60)
                                            : "";
                                    sb.append(String.format("   - Bài %d.%d: %s%s\n", i + 1, j + 1, lesson.getTitle(), duration));
                                }
                            } else {
                                sb.append("   - (Chưa có bài học nào trong chương này)\n");
                            }
                        }
                    }
                }
            } catch (Exception e) {
                log.warn("Không thể tải giáo trình curriculum cho courseId={}: {}", courseId, e.getMessage());
            }

            return sb.toString();

        } catch (Exception e) {
            log.error("Lỗi khi gọi course-service từ get_course_detail: {}", e.getMessage());
            return String.format("Không thể lấy thông tin chi tiết cho khóa học với ID: `%s`. Có thể khóa học không tồn tại hoặc dịch vụ đang bận.", courseId);
        }
    }

    @Tool(name = "get_my_courses", description = "Lấy danh sách các khóa học mà học viên hiện tại đang đăng ký theo học trên hệ thống cùng tiến độ học tập.")
    public String getMyCourses() {
        log.info("Tool get_my_courses called for authenticated user");
        try {
            ApiResponse<PageResponse<EnrollmentClientDto>> response = courseServiceClient.getMyEnrollments(0, 20);

            if (response == null || response.getData() == null || response.getData().getContent() == null || response.getData().getContent().isEmpty()) {
                return "Bạn hiện chưa đăng ký tham gia khóa học nào trên Zenki E-Learning.";
            }

            List<EnrollmentClientDto> enrollments = response.getData().getContent();
            StringBuilder sb = new StringBuilder();
            sb.append(String.format("Bạn đang đăng ký tham gia %d khóa học:\n\n", enrollments.size()));

            for (int i = 0; i < enrollments.size(); i++) {
                EnrollmentClientDto enr = enrollments.get(i);
                sb.append(String.format("%d. **%s**\n", i + 1, enr.getCourseTitle()));
                sb.append(String.format("   - ID khóa học: `%s`\n", enr.getCourseId()));
                sb.append(String.format("   - Tiến độ hoàn thành: %.1f%%\n", enr.getProgressPercentage() != null ? enr.getProgressPercentage().doubleValue() : 0.0));
                sb.append(String.format("   - Trạng thái: %s\n", enr.getEnrollmentStatus() != null ? enr.getEnrollmentStatus() : "Đang học"));
                sb.append(String.format("   - Vào học tiếp: `/learn/%s` (hoặc xem thông tin tại `/courses/%s`)\n\n", enr.getCourseId(), enr.getCourseId()));
            }

            return sb.toString();

        } catch (Exception e) {
            log.error("Lỗi khi gọi course-service từ get_my_courses: {}", e.getMessage());
            return "Không thể tải danh sách khóa học của bạn lúc này. Vui lòng kiểm tra phiên đăng nhập hoặc thử lại sau.";
        }
    }

    @Tool(name = "get_learning_progress", description = "Lấy chi tiết tiến độ học tập của học viên hiện tại trong một khóa học cụ thể (tỷ lệ %, số bài đã hoàn thành, danh sách các bài học tiếp theo).")
    public String getLearningProgress(
            @ToolParam(description = "ID của khóa học cần kiểm tra tiến độ học tập", required = true) String courseId
    ) {
        log.info("Tool get_learning_progress called for courseId={}", courseId);
        if (courseId == null || courseId.isBlank()) {
            return "Vui lòng cung cấp ID của khóa học cần kiểm tra tiến độ.";
        }

        try {
            ApiResponse<CourseProgressClientDto> response = courseServiceClient.getCourseProgress(courseId.trim());
            if (response == null || response.getData() == null) {
                return String.format("Bạn chưa ghi danh khóa học này hoặc không tìm thấy tiến độ cho khóa học ID: `%s`.", courseId);
            }

            CourseProgressClientDto progress = response.getData();
            StringBuilder sb = new StringBuilder();
            sb.append(String.format("### Tiến độ học tập khóa học: %s\n", progress.getCourseTitle()));
            sb.append(String.format("- **Tiến độ tổng quan:** %.1f%%\n",
                    progress.getProgressPercentage() != null ? progress.getProgressPercentage().doubleValue() : 0.0));
            sb.append(String.format("- **Trạng thái:** %s\n", progress.getEnrollmentStatus() != null ? progress.getEnrollmentStatus() : "Đang học"));

            int totalLessons = 0;
            int completedLessons = 0;
            List<String> nextLessons = new ArrayList<>();

            if (progress.getChapters() != null) {
                for (ChapterProgressClientDto chapter : progress.getChapters()) {
                    if (chapter.getLessons() != null) {
                        for (LessonProgressClientDto lesson : chapter.getLessons()) {
                            totalLessons++;
                            if ("COMPLETED".equalsIgnoreCase(lesson.getCompletionStatus())) {
                                completedLessons++;
                            } else if (nextLessons.size() < 3) {
                                nextLessons.add(String.format("Bài: %s (thuộc %s)", lesson.getLessonTitle(), chapter.getChapterTitle()));
                            }
                        }
                    }
                }
            }

            sb.append(String.format("- **Số bài học hoàn thành:** %d / %d bài\n", completedLessons, totalLessons));

            if (!nextLessons.isEmpty()) {
                sb.append("\n**Các bài học tiếp theo bạn nên học:**\n");
                for (String nextL : nextLessons) {
                    sb.append(String.format("  + %s\n", nextL));
                }
            } else if (totalLessons > 0 && completedLessons == totalLessons) {
                sb.append("\n🎉 Chúc mừng bạn đã hoàn thành 100% tất cả các bài học trong khóa học này!\n");
            }

            sb.append(String.format("\n👉 Tiếp tục học tại: `/learn/%s`\n", courseId.trim()));
            return sb.toString();

        } catch (Exception e) {
            log.error("Lỗi khi gọi course-service từ get_learning_progress: {}", e.getMessage());
            return String.format("Không thể lấy tiến độ học tập cho khóa học ID: `%s`. Vui lòng đảm bảo bạn đã ghi danh khóa học này.", courseId);
        }
    }

    @Tool(name = "get_learning_path", description = "Tạo lộ trình học tập logic theo vị trí mục tiêu (ví dụ: Java Backend, Frontend React, Fullstack...) dựa trên các khóa học thực tế đang có trên Zenki E-Learning.")
    public String getLearningPath(
            @ToolParam(description = "Vị trí hoặc định hướng nghề nghiệp mục tiêu (ví dụ: Java Backend, Frontend React, Fullstack...)", required = true) String targetRole
    ) {
        log.info("Tool get_learning_path called for targetRole={}", targetRole);
        if (targetRole == null || targetRole.isBlank()) {
            return "Vui lòng cung cấp định hướng hoặc vị trí mục tiêu bạn muốn theo đuổi (ví dụ: Java Backend, Frontend React, Fullstack...).";
        }

        try {
            ApiResponse<List<CourseClientDto>> response = courseServiceClient.getCourses(
                    targetRole.trim(), targetRole.trim(), null, null, 0, 20
            );

            List<CourseClientDto> allCourses = (response != null && response.getData() != null)
                    ? response.getData()
                    : List.of();

            if (allCourses.isEmpty()) {
                return String.format("Hiện tại chưa tìm thấy các khóa học tương ứng cho định hướng '%s' trên Zenki E-Learning. Bạn có thể thử tìm kiếm theo từ khóa ngôn ngữ cụ thể như Java, React, Python.", targetRole);
            }

            List<CourseClientDto> beginner = new ArrayList<>();
            List<CourseClientDto> intermediate = new ArrayList<>();
            List<CourseClientDto> advanced = new ArrayList<>();
            List<CourseClientDto> other = new ArrayList<>();

            for (CourseClientDto c : allCourses) {
                String lvl = c.getLevel() != null ? c.getLevel().toUpperCase() : "";
                if (lvl.contains("BEGINNER")) {
                    beginner.add(c);
                } else if (lvl.contains("INTERMEDIATE")) {
                    intermediate.add(c);
                } else if (lvl.contains("ADVANCED")) {
                    advanced.add(c);
                } else {
                    other.add(c);
                }
            }

            StringBuilder sb = new StringBuilder();
            sb.append(String.format("### Lộ trình học tập đề xuất cho định hướng: %s\n\n", targetRole));

            int step = 1;
            if (!beginner.isEmpty()) {
                sb.append(String.format("#### Giai đoạn %d: Nền tảng cơ bản (Beginner)\n", step++));
                for (CourseClientDto c : beginner) {
                    sb.append(String.format("- **%s** (`/courses/%s`)\n  %s\n", c.getTitle(), c.getId(), c.getDescription() != null ? c.getDescription() : ""));
                }
                sb.append("\n");
            }

            if (!intermediate.isEmpty()) {
                sb.append(String.format("#### Giai đoạn %d: Phát triển kỹ năng chuyên sâu (Intermediate)\n", step++));
                for (CourseClientDto c : intermediate) {
                    sb.append(String.format("- **%s** (`/courses/%s`)\n  %s\n", c.getTitle(), c.getId(), c.getDescription() != null ? c.getDescription() : ""));
                }
                sb.append("\n");
            }

            if (!advanced.isEmpty()) {
                sb.append(String.format("#### Giai đoạn %d: Nâng cao & Tối ưu hóa (Advanced)\n", step++));
                for (CourseClientDto c : advanced) {
                    sb.append(String.format("- **%s** (`/courses/%s`)\n  %s\n", c.getTitle(), c.getId(), c.getDescription() != null ? c.getDescription() : ""));
                }
                sb.append("\n");
            }

            if (!other.isEmpty() && beginner.isEmpty() && intermediate.isEmpty() && advanced.isEmpty()) {
                sb.append(String.format("#### Các khóa học phù hợp được tìm thấy:\n"));
                for (CourseClientDto c : other) {
                    sb.append(String.format("- **%s** (`/courses/%s`)\n", c.getTitle(), c.getId()));
                }
            }

            return sb.toString();

        } catch (Exception e) {
            log.error("Lỗi khi tạo lộ trình học từ get_learning_path: {}", e.getMessage());
            return String.format("Tạm thời không thể tổng hợp lộ trình học cho '%s'. Vui lòng thử lại sau.", targetRole);
        }
    }
}
