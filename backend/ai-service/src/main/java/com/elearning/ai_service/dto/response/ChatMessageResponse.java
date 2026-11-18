package com.elearning.ai_service.dto.response;

import com.elearning.ai_service.entity.SenderType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ChatMessageResponse {
    private String id;
    private String conversationId;
    private SenderType senderType;
    private String content;
    private String toolCallsData;
    private Integer tokensUsed;
    private String modelName;
    private Instant createdAt;
}
