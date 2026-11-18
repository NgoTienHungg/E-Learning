package com.elearning.ai_service.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AiChatResponse {
    private String conversationId;
    private String reply;
    private String model;
    private ChatMessageResponse userMessage;
    private ChatMessageResponse assistantMessage;
}
