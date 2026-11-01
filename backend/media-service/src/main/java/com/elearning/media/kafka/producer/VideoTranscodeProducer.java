package com.elearning.media.kafka.producer;

import com.elearning.media.kafka.dto.VideoTranscodeCommand;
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
public class VideoTranscodeProducer {

    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    @Value("${media.video-transcode-command-topic}")
    private String topicName;

    public void sendTranscodeCommand(VideoTranscodeCommand command) {
        try {
            String payload = objectMapper.writeValueAsString(command);
            log.info("Sending VideoTranscodeCommand to Kafka topic {}: mediaId={}", topicName, command.getMediaId());
            kafkaTemplate.send(topicName, command.getMediaId(), payload).get(10, TimeUnit.SECONDS);
            log.info("Successfully sent VideoTranscodeCommand for mediaId={}", command.getMediaId());
        } catch (Exception e) {
            log.error("Failed to send VideoTranscodeCommand for mediaId={}: {}", command.getMediaId(), e.getMessage(), e);
            throw new RuntimeException("Failed to publish video transcode command to Kafka", e);
        }
    }
}

