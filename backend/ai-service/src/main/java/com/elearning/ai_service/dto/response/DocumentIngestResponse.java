package com.elearning.ai_service.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocumentIngestResponse {
    private String lessonId;
    private String lessonTitle;
    private int chunksCount;
    private String status;
    private String message;
}
