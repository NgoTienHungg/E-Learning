package com.elearning.ai_service.controller;

import com.elearning.ai_service.dto.request.AiChatRequest;
import com.elearning.ai_service.dto.response.AiChatResponse;
import com.elearning.ai_service.dto.response.StreamChatChunk;
import com.elearning.ai_service.security.AuthenticatedUserId;
import com.elearning.ai_service.service.GeminiChatService;
import elearning.common.dto.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

@Slf4j
@RestController
@RequestMapping("/api/v1/ai")
@RequiredArgsConstructor
public class AiChatController {

    private final GeminiChatService geminiChatService;

    @PostMapping("/chat")
    public ApiResponse<AiChatResponse> chat(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody AiChatRequest request) {
        String userId = AuthenticatedUserId.from(jwt);
        AiChatResponse response = geminiChatService.chatWithConversation(request, userId);

        return ApiResponse.<AiChatResponse>builder()
                .code(HttpStatus.OK.value())
                .message("Gửi tin nhắn thành công")
                .data(response)
                .build();
    }

    @PostMapping(value = "/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public Flux<ServerSentEvent<StreamChatChunk>> streamChat(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody AiChatRequest request) {
        String userId = AuthenticatedUserId.from(jwt);
        return geminiChatService.streamChat(userId, request);
    }
}
