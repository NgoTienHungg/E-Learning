package com.elearning.ai_service.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class StreamChatChunk {

    private String event;          // "chunk" | "done" | "error"
    private String text;           // Text chunk for streaming
    private String conversationId; // Conversation ID
    private String messageId;      // Saved ASSISTANT message ID (on "done")
}
