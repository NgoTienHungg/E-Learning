package com.elearning.ai_service.controller;

import com.elearning.ai_service.dto.request.DocumentIngestRequest;
import com.elearning.ai_service.dto.response.DocumentIngestResponse;
import com.elearning.ai_service.service.DocumentIngestionService;
import elearning.common.dto.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@Slf4j
@RestController
@RequestMapping("/api/v1/ai/materials")
@RequiredArgsConstructor
public class DocumentIngestController {

    private final DocumentIngestionService documentIngestionService;

    @PostMapping("/ingest")
    public ApiResponse<DocumentIngestResponse> ingestDocument(@Valid @RequestBody DocumentIngestRequest request) {
        log.info("Received document ingestion request for lessonId={}", request.getLessonId());
        DocumentIngestResponse response = documentIngestionService.ingestDocument(request);

        return ApiResponse.<DocumentIngestResponse>builder()
                .code(HttpStatus.OK.value())
                .message("Lập chỉ mục tài liệu vào Qdrant thành công")
                .data(response)
                .build();
    }

    @PostMapping(value = "/ingest-file", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<DocumentIngestResponse> ingestDirectFile(
            @RequestParam("file") MultipartFile file,
            @RequestParam("courseId") String courseId,
            @RequestParam(value = "chapterId", required = false) String chapterId,
            @RequestParam("lessonId") String lessonId,
            @RequestParam("lessonTitle") String lessonTitle
    ) throws IOException {
        log.info("Received direct PDF file upload ingestion: fileName={}, lessonId={}", file.getOriginalFilename(), lessonId);

        DocumentIngestResponse response = documentIngestionService.ingestPdfBytes(
                file.getBytes(),
                courseId,
                chapterId,
                lessonId,
                lessonTitle,
                file.getOriginalFilename() != null ? file.getOriginalFilename() : "document.pdf"
        );

        return ApiResponse.<DocumentIngestResponse>builder()
                .code(HttpStatus.OK.value())
                .message("Tải lên và lập chỉ mục tệp PDF thành công")
                .data(response)
                .build();
    }
}
