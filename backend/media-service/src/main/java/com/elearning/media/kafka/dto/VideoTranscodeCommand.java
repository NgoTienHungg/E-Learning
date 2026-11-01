package com.elearning.media.kafka.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VideoTranscodeCommand {
    private String mediaId;
    private String lessonId;
    private String rawFilePath;
    private String bucket;
    private String userId;
}

