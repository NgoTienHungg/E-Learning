package com.elearning.ai_service.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocumentIngestRequest {

    @NotBlank(message = "courseId không được để trống")
    private String courseId;

    private String chapterId;

    @NotBlank(message = "lessonId không được để trống")
    private String lessonId;

    @NotBlank(message = "lessonTitle không được để trống")
    private String lessonTitle;

    @NotBlank(message = "documentUrl không được để trống")
    private String documentUrl;
}
