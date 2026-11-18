package com.elearning.ai_service.dto.response;

import com.elearning.ai_service.entity.ConversationStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConversationSummaryResponse {
    private String id;
    private String title;
    private ConversationStatus status;
    private Instant createdAt;
    private Instant updatedAt;
}
