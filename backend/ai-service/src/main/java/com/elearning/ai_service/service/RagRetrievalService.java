package com.elearning.ai_service.service;

import com.elearning.ai_service.client.CourseServiceClient;
import com.elearning.ai_service.dto.client.CourseProgressClientDto;
import elearning.common.dto.ApiResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.stereotype.Service;

import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class RagRetrievalService {

    private final VectorStore vectorStore;
    private final CourseServiceClient courseServiceClient;

    public String retrieveContext(String courseId, String query) {
        log.info("RAG retrieval requested for courseId={}, query='{}'", courseId, query);

        if (courseId == null || courseId.isBlank()) {
            return "Vui lòng cung cấp ID của khóa học cần tra cứu tài liệu.";
        }
        if (query == null || query.isBlank()) {
            return "Vui lòng nhập nội dung câu hỏi hoặc từ khóa cần tra cứu.";
        }

        // 1. Kiểm tra quyền truy cập bảo mật: Học viên phải ghi danh khóa học mới được tra cứu
        boolean isEnrolled = checkUserEnrollment(courseId.trim());
        if (!isEnrolled) {
            log.warn("Security check failed: authenticated user is not enrolled in courseId={}", courseId);
            return "Bạn chưa đăng ký tham gia khóa học này nên không có quyền truy cập và tra cứu tài liệu bài giảng nội bộ.";
        }

        // 2. Tìm kiếm ngữ nghĩa trong Vector Store (Qdrant) theo courseId
        try {
            Filter.Expression filter = new FilterExpressionBuilder().eq("courseId", courseId.trim()).build();
            SearchRequest searchRequest = SearchRequest.builder()
                    .query(query.trim())
                    .topK(4)
                    .filterExpression(filter)
                    .build();

            List<Document> matchedDocs = vectorStore.similaritySearch(searchRequest);

            if (matchedDocs == null || matchedDocs.isEmpty()) {
                return String.format("Không tìm thấy nội dung tài liệu nào trong khóa học ID `%s` liên quan đến: \"%s\".", courseId, query);
            }

            StringBuilder sb = new StringBuilder();
            sb.append(String.format("Tìm thấy %d đoạn trích dẫn tài liệu học tập phù hợp trong khóa học:\n\n", matchedDocs.size()));

            for (int i = 0; i < matchedDocs.size(); i++) {
                Document doc = matchedDocs.get(i);
                String lessonTitle = doc.getMetadata() != null
                        ? (String) doc.getMetadata().getOrDefault("lessonTitle", "Bài giảng")
                        : "Bài giảng";
                String sourceFile = doc.getMetadata() != null
                        ? (String) doc.getMetadata().getOrDefault("sourceFileName", "Tài liệu")
                        : "Tài liệu";

                sb.append(String.format("--- [Trích dẫn %d: Bài học \"%s\" | Tệp nguồn: %s] ---\n", i + 1, lessonTitle, sourceFile));
                sb.append(doc.getText() != null ? doc.getText().trim() : "").append("\n\n");
            }

            return sb.toString();

        } catch (Exception e) {
            log.error("Lỗi khi truy vấn Qdrant VectorStore cho courseId={}: {}", courseId, e.getMessage());
            return "Tạm thời không thể truy xuất dữ liệu từ hệ thống Vector Search. Vui lòng thử lại sau.";
        }
    }

    private boolean checkUserEnrollment(String courseId) {
        try {
            ApiResponse<CourseProgressClientDto> response = courseServiceClient.getCourseProgress(courseId);
            return response != null && response.getData() != null && response.getData().getCourseId() != null;
        } catch (Exception e) {
            log.warn("User enrollment verification failed for courseId={}: {}", courseId, e.getMessage());
            return false;
        }
    }
}
