package com.elearning.media.kafka.consumer;

import com.elearning.media.entity.MediaFile;
import com.elearning.media.enums.FileStatus;
import com.elearning.media.kafka.dto.VideoProcessedEvent;
import com.elearning.media.kafka.dto.VideoTranscodeCommand;
import com.elearning.media.kafka.producer.VideoProcessedProducer;
import com.elearning.media.repository.MediaFileRepository;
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
    private final MediaFileRepository mediaFileRepository;
    private final VideoProcessedProducer videoProcessedProducer;
    private final ObjectMapper objectMapper;

    @KafkaListener(
            topics = "${media.video-transcode-command-topic}",
            groupId = "${spring.kafka.consumer.group-id:media-service-transcode}"
    )
    public void consumeTranscodeCommand(String payload) throws Exception {
        log.info("Received VideoTranscodeCommand from Kafka: {}", payload);
        VideoTranscodeCommand command = objectMapper.readValue(payload, VideoTranscodeCommand.class);
        hlsTranscodeService.transcodeToHls(command.getMediaId(), command.getLessonId(), command.getUserId());
    }

    @KafkaListener(
            topics = "${media.video-transcode-command-topic}.DLT",
            groupId = "${spring.kafka.consumer.group-id:media-service-transcode}-dlt"
    )
    public void consumeDlt(String payload) {
        log.error("Received message in Dead Letter Topic (DLT): {}", payload);
        try {
            VideoTranscodeCommand command = objectMapper.readValue(payload, VideoTranscodeCommand.class);
            if (command.getMediaId() != null) {
                MediaFile mediaFile = mediaFileRepository.findById(command.getMediaId()).orElse(null);
                if (mediaFile != null && mediaFile.getStatus() != FileStatus.READY) {
                    mediaFile.setStatus(FileStatus.FAILED);
                    mediaFile.setErrorMessage("Exhausted all retries for HLS transcoding");
                    mediaFileRepository.save(mediaFile);

                    videoProcessedProducer.sendProcessedEvent(VideoProcessedEvent.builder()
                            .mediaId(mediaFile.getId())
                            .lessonId(command.getLessonId())
                            .status("FAILED")
                            .errorMessage("Exhausted all retries for HLS transcoding")
                            .userId(command.getUserId())
                            .build());
                }
            }
        } catch (Exception e) {
            log.error("Failed to process DLT record: {}", e.getMessage(), e);
        }
    }
}

