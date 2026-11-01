package com.elearning.course.kafka.consumer;

import com.elearning.course.entity.Lesson;
import com.elearning.course.kafka.dto.VideoProcessedEvent;
import com.elearning.course.repository.LessonRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Slf4j
@RequiredArgsConstructor
public class VideoProcessedConsumer {

    private final LessonRepository lessonRepository;
    private final ObjectMapper objectMapper;

    @KafkaListener(
            topics = "${media.video-processed-event-topic:video-processed-event-topic}",
            groupId = "${media.video-processed-consumer-group:course-service-video-consumer}"
    )
    @Transactional
    public void consumeVideoProcessedEvent(String payload) {
        log.info("course-service received VideoProcessedEvent from Kafka: {}", payload);
        try {
            VideoProcessedEvent event = objectMapper.readValue(payload, VideoProcessedEvent.class);
            if (event.getLessonId() == null || event.getLessonId().isBlank()) {
                log.info("VideoProcessedEvent does not have lessonId, skip auto-update for Lesson");
                return;
            }

            if (!"READY".equalsIgnoreCase(event.getStatus())) {
                log.warn("Video transcode failed for mediaId={}, lessonId={}. Error: {}",
                        event.getMediaId(), event.getLessonId(), event.getErrorMessage());
                return;
            }

            Lesson lesson = lessonRepository.findById(event.getLessonId()).orElse(null);
            if (lesson == null) {
                log.warn("Lesson not found with ID {} to update videoUrl", event.getLessonId());
                return;
            }

            lesson.setVideoUrl(event.getHlsMasterPath());
            lessonRepository.save(lesson);
            log.info("Successfully auto-updated Lesson ID {} with videoUrl: {}",
                    lesson.getId(), event.getHlsMasterPath());

        } catch (Exception e) {
            log.error("Failed to process VideoProcessedEvent: {}", e.getMessage(), e);
        }
    }
}
