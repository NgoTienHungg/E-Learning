package com.elearning.course.kafka.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VideoProcessedEvent {
    private String mediaId;
    private String lessonId;
    private String hlsMasterPath;
    private String status; // READY, FAILED
    private String errorMessage;
    private String userId;
}

