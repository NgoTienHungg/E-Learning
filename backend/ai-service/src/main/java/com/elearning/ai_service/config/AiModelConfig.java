package com.elearning.ai_service.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AiModelConfig {

    @Bean
    public ChatClient chatClient(ChatClient.Builder chatClientBuilder) {
        return chatClientBuilder.build();
    }

    @Bean
    public EmbeddingModel embeddingModel(
            @Value("${spring.ai.google.genai.api-key:${GEMINI_API_KEY:}}") String apiKey,
            @Value("${spring.ai.google.genai.embedding.options.model:${GEMINI_EMBEDDING_MODEL:text-embedding-004}}") String embeddingModel) {
        return new GeminiEmbeddingModel(apiKey, embeddingModel);
    }
}
