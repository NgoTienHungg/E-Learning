package com.elearning.ai_service.service;

import com.elearning.ai_service.dto.request.ConversationCreateRequest;
import com.elearning.ai_service.dto.response.ChatMessageResponse;
import com.elearning.ai_service.dto.response.ConversationResponse;
import com.elearning.ai_service.dto.response.ConversationSummaryResponse;
import com.elearning.ai_service.entity.ChatConversation;
import com.elearning.ai_service.entity.ChatMessage;
import com.elearning.ai_service.entity.ConversationStatus;
import com.elearning.ai_service.repository.ChatConversationRepository;
import com.elearning.ai_service.repository.ChatMessageRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class ConversationService {

    private final ChatConversationRepository chatConversationRepository;
    private final ChatMessageRepository chatMessageRepository;

    @Transactional
    public ConversationResponse createConversation(String userId, ConversationCreateRequest request) {
        String title = (request != null && request.getTitle() != null && !request.getTitle().isBlank())
                ? request.getTitle().trim()
                : "Cuộc trò chuyện mới";

        ChatConversation conversation = ChatConversation.builder()
                .userId(userId)
                .title(title)
                .status(ConversationStatus.ACTIVE)
                .build();

        ChatConversation saved = chatConversationRepository.save(conversation);
        log.info("Created new conversation: id={}, userId={}", saved.getId(), userId);

        return toConversationResponse(saved, List.of());
    }

    @Transactional(readOnly = true)
    public Page<ConversationSummaryResponse> getUserConversations(String userId, Pageable pageable) {
        Page<ChatConversation> page = chatConversationRepository
                .findByUserIdAndStatusOrderByUpdatedAtDesc(userId, ConversationStatus.ACTIVE, pageable);

        return page.map(this::toSummaryResponse);
    }

    @Transactional(readOnly = true)
    public ConversationResponse getConversationDetail(String conversationId, String authenticatedUserId) {
        ChatConversation conversation = chatConversationRepository.findById(conversationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy cuộc trò chuyện"));

        if (!conversation.getUserId().equals(authenticatedUserId)) {
            log.warn("Access denied: user {} attempted to access conversation {} owned by {}",
                    authenticatedUserId, conversationId, conversation.getUserId());
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Bạn không có quyền truy cập cuộc trò chuyện này");
        }

        List<ChatMessage> messages = chatMessageRepository.findByConversationIdOrderByCreatedAtAsc(conversationId);
        return toConversationResponse(conversation, messages);
    }

    @Transactional
    public void deleteConversation(String conversationId, String authenticatedUserId) {
        ChatConversation conversation = chatConversationRepository.findById(conversationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy cuộc trò chuyện"));

        if (!conversation.getUserId().equals(authenticatedUserId)) {
            log.warn("Access denied: user {} attempted to delete conversation {} owned by {}",
                    authenticatedUserId, conversationId, conversation.getUserId());
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Bạn không có quyền xóa cuộc trò chuyện này");
        }

        conversation.setStatus(ConversationStatus.DELETED);
        conversation.setUpdatedAt(Instant.now());
        chatConversationRepository.save(conversation);
        log.info("Soft-deleted conversation: id={}, userId={}", conversationId, authenticatedUserId);
    }

    public ConversationResponse toConversationResponse(ChatConversation conversation, List<ChatMessage> messages) {
        List<ChatMessageResponse> messageResponses = (messages != null)
                ? messages.stream().map(this::toMessageResponse).collect(Collectors.toList())
                : List.of();

        return ConversationResponse.builder()
                .id(conversation.getId())
                .userId(conversation.getUserId())
                .title(conversation.getTitle())
                .status(conversation.getStatus())
                .createdAt(conversation.getCreatedAt())
                .updatedAt(conversation.getUpdatedAt())
                .messages(messageResponses)
                .build();
    }

    public ConversationSummaryResponse toSummaryResponse(ChatConversation conversation) {
        return ConversationSummaryResponse.builder()
                .id(conversation.getId())
                .title(conversation.getTitle())
                .status(conversation.getStatus())
                .createdAt(conversation.getCreatedAt())
                .updatedAt(conversation.getUpdatedAt())
                .build();
    }

    public ChatMessageResponse toMessageResponse(ChatMessage message) {
        return ChatMessageResponse.builder()
                .id(message.getId())
                .conversationId(message.getConversation() != null ? message.getConversation().getId() : null)
                .senderType(message.getSenderType())
                .content(message.getContent())
                .toolCallsData(message.getToolCallsData())
                .tokensUsed(message.getTokensUsed())
                .modelName(message.getModelName())
                .createdAt(message.getCreatedAt())
                .build();
    }
}
