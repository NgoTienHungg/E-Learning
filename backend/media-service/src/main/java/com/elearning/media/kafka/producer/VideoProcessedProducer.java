package com.elearning.media.kafka.producer;

import com.elearning.media.kafka.dto.VideoProcessedEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Component
@Slf4j
@RequiredArgsConstructor
public class VideoProcessedProducer {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    @Value("${media.video-processed-event-topic}")
    private String topicName;

    public void sendProcessedEvent(VideoProcessedEvent event) {
        try {
            String payload = objectMapper.writeValueAsString(event);
            log.info("Publishing VideoProcessedEvent to Kafka topic {}: mediaId={}, status={}",
                    topicName, event.getMediaId(), event.getStatus());
            kafkaTemplate.send(topicName, event.getMediaId(), payload).get(10, TimeUnit.SECONDS);
            log.info("Successfully published VideoProcessedEvent for mediaId={}", event.getMediaId());
        } catch (Exception e) {
            log.error("Failed to publish VideoProcessedEvent for mediaId={}: {}", event.getMediaId(), e.getMessage(), e);
        }
    }
}

