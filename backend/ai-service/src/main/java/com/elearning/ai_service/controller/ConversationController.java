package com.elearning.ai_service.controller;

import com.elearning.ai_service.dto.request.ConversationCreateRequest;
import com.elearning.ai_service.dto.response.ConversationResponse;
import com.elearning.ai_service.dto.response.ConversationSummaryResponse;
import com.elearning.ai_service.security.AuthenticatedUserId;
import com.elearning.ai_service.service.ConversationService;
import elearning.common.dto.ApiResponse;
import elearning.common.dto.MetaData;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Slf4j
@RestController
@RequestMapping("/api/v1/ai/conversations")
@RequiredArgsConstructor
public class ConversationController {

    private final ConversationService conversationService;

    @PostMapping
    public ApiResponse<ConversationResponse> createConversation(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody(required = false) ConversationCreateRequest request) {
        String userId = AuthenticatedUserId.from(jwt);
        ConversationResponse response = conversationService.createConversation(userId, request);

        return ApiResponse.<ConversationResponse>builder()
                .code(HttpStatus.CREATED.value())
                .message("Tạo cuộc trò chuyện thành công")
                .data(response)
                .build();
    }

    @GetMapping
    public ApiResponse<List<ConversationSummaryResponse>> getUserConversations(
            @AuthenticationPrincipal Jwt jwt,
            @PageableDefault(page = 0, size = 20) Pageable pageable) {
        String userId = AuthenticatedUserId.from(jwt);
        Page<ConversationSummaryResponse> page = conversationService.getUserConversations(userId, pageable);

        MetaData metaData = MetaData.builder()
                .currentPage(page.getNumber())
                .pageSize(page.getSize())
                .totalPages(page.getTotalPages())
                .totalItems(page.getTotalElements())
                .build();

        return ApiResponse.<List<ConversationSummaryResponse>>builder()
                .code(HttpStatus.OK.value())
                .message("Lấy danh sách cuộc trò chuyện thành công")
                .data(page.getContent())
                .metaData(metaData)
                .build();
    }

    @GetMapping("/{id}")
    public ApiResponse<ConversationResponse> getConversation(
            @PathVariable("id") String id,
            @AuthenticationPrincipal Jwt jwt) {
        String userId = AuthenticatedUserId.from(jwt);
        ConversationResponse response = conversationService.getConversationDetail(id, userId);

        return ApiResponse.<ConversationResponse>builder()
                .code(HttpStatus.OK.value())
                .message("Lấy thông tin cuộc trò chuyện thành công")
                .data(response)
                .build();
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> deleteConversation(
            @PathVariable("id") String id,
            @AuthenticationPrincipal Jwt jwt) {
        String userId = AuthenticatedUserId.from(jwt);
        conversationService.deleteConversation(id, userId);

        return ApiResponse.<Void>builder()
                .code(HttpStatus.OK.value())
                .message("Xóa cuộc trò chuyện thành công")
                .build();
    }
}
