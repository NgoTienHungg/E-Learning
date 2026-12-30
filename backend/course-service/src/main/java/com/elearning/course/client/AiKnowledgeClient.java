package com.elearning.course.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@Component
public class AiKnowledgeClient {
    private static final Logger logger = LoggerFactory.getLogger(AiKnowledgeClient.class);

    private final RestClient restClient;

    public AiKnowledgeClient(@Value("${ai.service-url:http://localhost:8090}") String baseUrl) {
        this.restClient = RestClient.builder().baseUrl(baseUrl).build();
    }

    public void syncCourse(String courseId, String accessToken) {
        try {
            restClient.post()
                    .uri("/api/v1/ai/knowledge/sync/{courseId}", courseId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException exception) {
            logger.error("AI indexing failed for course {}", courseId, exception);
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "Dữ liệu đã lưu nhưng AI chưa đồng bộ được tài liệu; hãy thử đồng bộ lại.",
                    exception);
        }
    }
}
