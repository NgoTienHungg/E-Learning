package com.elearning.ai_service.service;

import com.elearning.ai_service.client.MediaServiceClient;
import com.elearning.ai_service.dto.request.DocumentIngestRequest;
import com.elearning.ai_service.dto.response.DocumentIngestResponse;
import com.elearning.ai_service.exception.AiServiceException;
import feign.Response;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentIngestionService {

    private final VectorStore vectorStore;
    private final MediaServiceClient mediaServiceClient;

    public DocumentIngestResponse ingestDocument(DocumentIngestRequest request) {
        log.info("Starting document ingestion for courseId={}, lessonId={}, url={}",
                request.getCourseId(), request.getLessonId(), request.getDocumentUrl());

        byte[] pdfBytes = downloadPdfBytes(request.getDocumentUrl());
        return processAndStorePdf(
                pdfBytes,
                request.getCourseId(),
                request.getChapterId(),
                request.getLessonId(),
                request.getLessonTitle(),
                extractFileName(request.getDocumentUrl())
        );
    }

    public DocumentIngestResponse ingestPdfBytes(
            byte[] pdfBytes,
            String courseId,
            String chapterId,
            String lessonId,
            String lessonTitle,
            String sourceFileName
    ) {
        return processAndStorePdf(pdfBytes, courseId, chapterId, lessonId, lessonTitle, sourceFileName);
    }

    private DocumentIngestResponse processAndStorePdf(
            byte[] pdfBytes,
            String courseId,
            String chapterId,
            String lessonId,
            String lessonTitle,
            String sourceFileName
    ) {
        if (pdfBytes == null || pdfBytes.length == 0) {
            throw new AiServiceException("Dữ liệu tệp PDF bị rỗng.", HttpStatus.BAD_REQUEST);
        }

        // 1. Trích xuất văn bản bằng Apache PDFBox
        String extractedText;
        try (PDDocument document = Loader.loadPDF(pdfBytes)) {
            PDFTextStripper stripper = new PDFTextStripper();
            extractedText = stripper.getText(document);
        } catch (Exception e) {
            log.error("Lỗi khi giải mã nội dung PDF cho lessonId={}: {}", lessonId, e.getMessage());
            throw new AiServiceException("Không thể đọc hoặc trích xuất văn bản từ tệp PDF: " + e.getMessage(),
                    HttpStatus.UNPROCESSABLE_ENTITY);
        }

        if (extractedText == null || extractedText.isBlank()) {
            throw new AiServiceException("Tài liệu PDF không có nội dung văn bản có thể trích xuất.", HttpStatus.BAD_REQUEST);
        }

        // 2. Tạo Root Document với Metadata chuẩn
        Map<String, Object> metadata = new HashMap<>();
        metadata.put("courseId", courseId);
        metadata.put("chapterId", chapterId != null ? chapterId : "");
        metadata.put("lessonId", lessonId);
        metadata.put("lessonTitle", lessonTitle);
        metadata.put("sourceFileName", sourceFileName);

        Document rootDoc = new Document(extractedText, metadata);

        // 3. Phân đoạn ngữ nghĩa (Token Chunking)
        TokenTextSplitter splitter = TokenTextSplitter.builder()
                .withChunkSize(600)
                .withMinChunkSizeChars(50)
                .build();

        List<Document> chunks = splitter.split(List.of(rootDoc));
        log.info("Extracted {} chunks from PDF (length: {} chars) for lessonId={}",
                chunks.size(), extractedText.length(), lessonId);

        // 4. Idempotency: Xóa vector cũ của bài học này nếu đã từng lập chỉ mục
        try {
            vectorStore.delete(new FilterExpressionBuilder().eq("lessonId", lessonId).build());
            log.info("Deleted existing vectors for lessonId={} before re-indexing", lessonId);
        } catch (Exception e) {
            log.warn("Notice while deleting old vectors for lessonId={}: {}", lessonId, e.getMessage());
        }

        // 5. Lưu các chunks vào Vector Store (Qdrant)
        try {
            vectorStore.add(chunks);
            log.info("Successfully added {} vectors into VectorStore for lessonId={}", chunks.size(), lessonId);
        } catch (Exception e) {
            log.error("Lỗi khi nạp vectors vào Qdrant cho lessonId={}: {}", lessonId, e.getMessage());
            throw new AiServiceException("Không thể kết nối hoặc lưu dữ liệu vào Qdrant Vector Store: " + e.getMessage(),
                    HttpStatus.BAD_GATEWAY);
        }

        return DocumentIngestResponse.builder()
                .lessonId(lessonId)
                .lessonTitle(lessonTitle)
                .chunksCount(chunks.size())
                .status("SUCCESS")
                .message("Đã lập chỉ mục thành công " + chunks.size() + " đoạn ngữ nghĩa vào Qdrant")
                .build();
    }

    private byte[] downloadPdfBytes(String documentUrl) {
        String objectName = extractObjectName(documentUrl);
        log.info("Downloading PDF objectName='{}' from media-service", objectName);

        try (Response response = mediaServiceClient.downloadFile(objectName)) {
            if (response.status() >= 400 || response.body() == null) {
                throw new AiServiceException("Không thể tải file tài liệu từ Media Service (Mã phản hồi: " + response.status() + ")",
                        HttpStatus.BAD_GATEWAY);
            }

            try (InputStream in = response.body().asInputStream()) {
                return in.readAllBytes();
            }
        } catch (AiServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error("Lỗi khi tải tệp từ media-service: {}", e.getMessage());
            throw new AiServiceException("Lỗi kết nối tới Media Service khi tải file tài liệu: " + e.getMessage(),
                    HttpStatus.BAD_GATEWAY);
        }
    }

    private String extractObjectName(String url) {
        if (url == null || url.isBlank()) {
            return "";
        }
        if (url.contains("objectName=")) {
            int idx = url.indexOf("objectName=") + "objectName=".length();
            int endIdx = url.indexOf("&", idx);
            return endIdx != -1 ? url.substring(idx, endIdx) : url.substring(idx);
        }
        if (url.startsWith("/media/download/")) {
            return url.substring("/media/download/".length());
        }
        return url;
    }

    private String extractFileName(String url) {
        if (url == null || url.isBlank()) {
            return "document.pdf";
        }
        int lastSlash = url.lastIndexOf('/');
        return (lastSlash != -1 && lastSlash < url.length() - 1) ? url.substring(lastSlash + 1) : url;
    }
}
