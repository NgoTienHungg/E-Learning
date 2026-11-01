package com.elearning.media.kafka.consumer;

import com.elearning.media.kafka.dto.VideoTranscodeCommand;
import com.elearning.media.service.HlsTranscodeService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
@Slf4j
@RequiredArgsConstructor
public class VideoTranscodeConsumer {

    private final HlsTranscodeService hlsTranscodeService;
    private final ObjectMapper objectMapper;

    @KafkaListener(
            topics = "${media.video-transcode-command-topic}",
            groupId = "${spring.kafka.consumer.group-id:media-service-transcode}"
    )
    public void consumeTranscodeCommand(String payload) {
        log.info("Received VideoTranscodeCommand from Kafka: {}", payload);
        try {
            VideoTranscodeCommand command = objectMapper.readValue(payload, VideoTranscodeCommand.class);
            hlsTranscodeService.transcodeToHls(command.getMediaId(), command.getLessonId(), command.getUserId());
        } catch (Exception e) {
            log.error("Failed to process VideoTranscodeCommand: {}", e.getMessage(), e);
        }
    }
}

