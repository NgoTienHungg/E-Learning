package com.elearning.ai_service.service;

import com.elearning.ai_service.dto.request.AiChatRequest;
import com.elearning.ai_service.dto.response.AiChatResponse;
import com.elearning.ai_service.dto.response.StreamChatChunk;
import com.elearning.ai_service.entity.ChatConversation;
import com.elearning.ai_service.entity.ChatMessage;
import com.elearning.ai_service.entity.ConversationStatus;
import com.elearning.ai_service.entity.SenderType;
import com.elearning.ai_service.exception.AiServiceException;
import com.elearning.ai_service.prompt.SystemPromptProvider;
import com.elearning.ai_service.repository.ChatConversationRepository;
import com.elearning.ai_service.repository.ChatMessageRepository;
import com.elearning.ai_service.tool.CourseTools;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class GeminiChatService {

    private final ChatClient chatClient;
    private final SystemPromptProvider systemPromptProvider;
    private final ChatConversationRepository chatConversationRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final ConversationService conversationService;
    private final CourseTools courseTools;

    @Value("${spring.ai.google.genai.chat.options.model:gemini-2.5-flash}")
    private String modelName;

    @Value("${spring.ai.google.genai.api-key:}")
    private String apiKey;

    @Transactional
    public AiChatResponse chatWithConversation(AiChatRequest request, String authenticatedUserId) {
        validateApiKey();

        if (request == null || request.getMessage() == null || request.getMessage().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Nội dung tin nhắn không được để trống");
        }

        ChatConversation conversation;
        if (request.getConversationId() != null && !request.getConversationId().isBlank()) {
            conversation = chatConversationRepository.findById(request.getConversationId())
                    .orElseThrow(
                            () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy cuộc trò chuyện"));

            if (!conversation.getUserId().equals(authenticatedUserId)) {
                log.warn("Access denied: user {} attempted to chat in conversation {} owned by {}",
                        authenticatedUserId, conversation.getId(), conversation.getUserId());
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Bạn không có quyền truy cập cuộc trò chuyện này");
            }

            if (conversation.getStatus() == ConversationStatus.DELETED) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cuộc trò chuyện đã bị xóa");
            }
        } else {
            String generatedTitle = generateTitle(request.getMessage());
            conversation = ChatConversation.builder()
                    .userId(authenticatedUserId)
                    .title(generatedTitle)
                    .status(ConversationStatus.ACTIVE)
                    .build();
            conversation = chatConversationRepository.save(conversation);
            log.info("Auto-created new conversation id={} for user={}", conversation.getId(), authenticatedUserId);
        }

        // 1. Lưu tin nhắn USER vào DB
        ChatMessage userMsg = ChatMessage.builder()
                .conversation(conversation)
                .senderType(SenderType.USER)
                .content(request.getMessage().trim())
                .build();
        userMsg = chatMessageRepository.save(userMsg);

        // 2. Nạp tối đa 5 tin nhắn gần nhất làm ngữ cảnh lịch sử (trừ tin nhắn vừa
        // thêm)
        List<ChatMessage> recentMessages = chatMessageRepository
                .findTop10ByConversationIdOrderByCreatedAtDesc(conversation.getId());

        List<ChatMessage> historyList = new ArrayList<>();
        for (ChatMessage msg : recentMessages) {
            if (!msg.getId().equals(userMsg.getId())) {
                historyList.add(msg);
            }
            if (historyList.size() >= 5) {
                break;
            }
        }
        Collections.reverse(historyList);

        String contextMemory = buildHistoryContext(historyList);
        String finalSystemPrompt = systemPromptProvider.getSystemPromptWithContext(contextMemory);
        Map<String, Object> toolContext = buildToolContext();

        // 3. Gọi Gemini qua ChatClient kèm CourseTools
        String assistantReply;
        try {
            log.info("Calling Gemini model {} with tools and {} history messages for conversation {}",
                    modelName, historyList.size(), conversation.getId());

            assistantReply = chatClient.prompt()
                    .system(finalSystemPrompt)
                    .tools(courseTools)
                    .toolContext(toolContext)
                    .user(request.getMessage().trim())
                    .call()
                    .content();

            if (assistantReply == null || assistantReply.isBlank()) {
                throw new AiServiceException(
                        "Không nhận được phản hồi nội dung từ Gemini AI.",
                        HttpStatus.INTERNAL_SERVER_ERROR);
            }
        } catch (AiServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error("Lỗi khi giao tiếp với Gemini AI: {}", e.getMessage());
            handleGeminiException(e);
            throw new AiServiceException(
                    "Đã xảy ra lỗi không xác định khi giao tiếp với Gemini AI.",
                    HttpStatus.INTERNAL_SERVER_ERROR);
        }

        // 4. Lưu phản hồi ASSISTANT vào DB và cập nhật updatedAt
        ChatMessage assistantMsg = ChatMessage.builder()
                .conversation(conversation)
                .senderType(SenderType.ASSISTANT)
                .content(assistantReply)
                .modelName(modelName)
                .build();
        assistantMsg = chatMessageRepository.save(assistantMsg);

        conversation.setUpdatedAt(Instant.now());
        chatConversationRepository.save(conversation);

        return AiChatResponse.builder()
                .conversationId(conversation.getId())
                .reply(assistantReply)
                .model(modelName)
                .userMessage(conversationService.toMessageResponse(userMsg))
                .assistantMessage(conversationService.toMessageResponse(assistantMsg))
                .build();
    }

    public Flux<ServerSentEvent<StreamChatChunk>> streamChat(String authenticatedUserId, AiChatRequest request) {
        validateApiKey();

        if (request == null || request.getMessage() == null || request.getMessage().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Nội dung tin nhắn không được để trống");
        }

        ChatConversation conversation;
        if (request.getConversationId() != null && !request.getConversationId().isBlank()) {
            conversation = chatConversationRepository.findById(request.getConversationId())
                    .orElseThrow(
                            () -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy cuộc trò chuyện"));

            if (!conversation.getUserId().equals(authenticatedUserId)) {
                log.warn("Access denied: user {} attempted to stream chat in conversation {} owned by {}",
                        authenticatedUserId, conversation.getId(), conversation.getUserId());
                throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                        "Bạn không có quyền truy cập cuộc trò chuyện này");
            }

            if (conversation.getStatus() == ConversationStatus.DELETED) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Cuộc trò chuyện đã bị xóa");
            }
        } else {
            String generatedTitle = generateTitle(request.getMessage());
            conversation = ChatConversation.builder()
                    .userId(authenticatedUserId)
                    .title(generatedTitle)
                    .status(ConversationStatus.ACTIVE)
                    .build();
            conversation = chatConversationRepository.save(conversation);
            log.info("Auto-created new conversation id={} for user={}", conversation.getId(), authenticatedUserId);
        }

        final String conversationId = conversation.getId();
        final ChatConversation finalConversation = conversation;

        // 1. Lưu tin nhắn USER vào DB
        ChatMessage userMsg = ChatMessage.builder()
                .conversation(finalConversation)
                .senderType(SenderType.USER)
                .content(request.getMessage().trim())
                .build();
        userMsg = chatMessageRepository.save(userMsg);

        // 2. Nạp tối đa 5 tin nhắn gần nhất làm Context Memory (trừ tin nhắn vừa lưu)
        List<ChatMessage> recentMessages = chatMessageRepository
                .findTop10ByConversationIdOrderByCreatedAtDesc(conversationId);

        List<ChatMessage> historyList = new ArrayList<>();
        for (ChatMessage msg : recentMessages) {
            if (!msg.getId().equals(userMsg.getId())) {
                historyList.add(msg);
            }
            if (historyList.size() >= 5) {
                break;
            }
        }
        Collections.reverse(historyList);

        String contextMemory = buildHistoryContext(historyList);
        String finalSystemPrompt = systemPromptProvider.getSystemPromptWithContext(contextMemory);
        Map<String, Object> toolContext = buildToolContext();

        // 3. Gọi Gemini stream content
        Flux<String> contentFlux = chatClient.prompt()
                .system(finalSystemPrompt)
                .tools(courseTools)
                .toolContext(toolContext)
                .user(request.getMessage().trim())
                .stream()
                .content();

        StringBuilder fullTextBuilder = new StringBuilder();

        Flux<ServerSentEvent<StreamChatChunk>> chunkFlux = contentFlux
                .filter(chunk -> chunk != null && !chunk.isEmpty())
                .map(chunk -> {
                    fullTextBuilder.append(chunk);
                    StreamChatChunk chunkDto = StreamChatChunk.builder()
                            .event("chunk")
                            .text(chunk)
                            .conversationId(conversationId)
                            .build();
                    return ServerSentEvent.<StreamChatChunk>builder()
                            .event("chunk")
                            .data(chunkDto)
                            .build();
                });

        Flux<ServerSentEvent<StreamChatChunk>> doneFlux = Flux.defer(() -> {
            String fullResponse = fullTextBuilder.toString();
            log.info("Stream completed for conversation {}. Total length: {}", conversationId, fullResponse.length());

            ChatMessage assistantMsg = ChatMessage.builder()
                    .conversation(finalConversation)
                    .senderType(SenderType.ASSISTANT)
                    .content(fullResponse)
                    .modelName(modelName)
                    .build();
            assistantMsg = chatMessageRepository.save(assistantMsg);

            finalConversation.setUpdatedAt(Instant.now());
            chatConversationRepository.save(finalConversation);

            StreamChatChunk doneDto = StreamChatChunk.builder()
                    .event("done")
                    .conversationId(conversationId)
                    .messageId(assistantMsg.getId())
                    .build();

            return Flux.just(ServerSentEvent.<StreamChatChunk>builder()
                    .event("done")
                    .data(doneDto)
                    .build());
        });

        return chunkFlux.concatWith(doneFlux)
                .onErrorResume(e -> {
                    log.error("Error occurred during streaming chat: {}", e.getMessage());
                    StreamChatChunk errorDto = StreamChatChunk.builder()
                            .event("error")
                            .text("Đã xảy ra sự cố trong quá trình giao tiếp với AI. Vui lòng thử lại sau.")
                            .conversationId(conversationId)
                            .build();
                    return Flux.just(ServerSentEvent.<StreamChatChunk>builder()
                            .event("error")
                            .data(errorDto)
                            .build());
                });
    }

    private Map<String, Object> buildToolContext() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken jwtAuthentication) {
            return Map.of("jwtToken", jwtAuthentication.getToken().getTokenValue());
        }
        return Map.of();
    }

    private String buildHistoryContext(List<ChatMessage> history) {
        if (history == null || history.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        sb.append("--- LỊCH SỬ TRÒ CHUYỆN GẦN ĐÂY ---\n");
        for (ChatMessage msg : history) {
            String sender = msg.getSenderType() == SenderType.USER ? "Người dùng" : "Zenki AI";
            sb.append(sender).append(": ").append(msg.getContent()).append("\n");
        }
        sb.append("--- HẾT LỊCH SỬ TRÒ CHUYỆN ---");
        return sb.toString();
    }

    private String generateTitle(String message) {
        if (message == null || message.isBlank()) {
            return "Cuộc trò chuyện mới";
        }
        String trimmed = message.trim().replaceAll("\\s+", " ");
        String[] words = trimmed.split(" ");
        if (words.length <= 7) {
            return trimmed.length() > 100 ? trimmed.substring(0, 100) : trimmed;
        }
        StringBuilder title = new StringBuilder();
        for (int i = 0; i < 7; i++) {
            title.append(words[i]).append(" ");
        }
        String result = title.toString().trim();
        return result.length() > 100 ? result.substring(0, 100) + "..." : result + "...";
    }

    private void validateApiKey() {
        if (apiKey == null || apiKey.isBlank() || apiKey.contains("your-gemini-api-key")) {
            log.error("GEMINI_API_KEY is not configured or empty.");
            throw new AiServiceException(
                    "Gemini API Key chưa được cấu hình. Vui lòng kiểm tra biến môi trường GEMINI_API_KEY trong file .env.",
                    HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    private void handleGeminiException(Exception e) {
        String msg = (e.getMessage() != null) ? e.getMessage().toLowerCase() : "";

        if (msg.contains("api_key_invalid") || msg.contains("invalid api key") || msg.contains("401") || msg.contains("403") || msg.contains("permission_denied")) {
            throw new AiServiceException(
                    "Xác thực Gemini API không thành công. Vui lòng kiểm tra lại cấu hình GEMINI_API_KEY trong file .env.",
                    HttpStatus.UNAUTHORIZED
            );
        }

        if (msg.contains("429") || msg.contains("resource_exhausted") || msg.contains("quota")) {
            throw new AiServiceException(
                    "Hệ thống AI đang quá tải hoặc đã vượt hạn ngạch yêu cầu (Rate Limit). Vui lòng thử lại sau ít phút.",
                    HttpStatus.TOO_MANY_REQUESTS
            );
        }

        if (msg.contains("connect") || msg.contains("timeout") || msg.contains("unknownhost") || msg.contains("connection refused")) {
            throw new AiServiceException(
                    "Không thể kết nối đến máy chủ Google Gemini. Vui lòng kiểm tra kết nối mạng của hệ thống.",
                    HttpStatus.BAD_GATEWAY
            );
        }
    }
}
