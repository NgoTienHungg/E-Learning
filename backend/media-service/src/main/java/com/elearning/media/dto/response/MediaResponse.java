package com.elearning.media.dto.response;

import com.elearning.media.enums.FileStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class MediaResponse {
    private String id;
    private String fileName;
    private String originalFileName;
    private String contentType;
    private long size;
    private String url;
    private String bucket;
    private FileStatus status;
    private String hlsMasterPath;
    private String hlsMasterUrl;
    private Integer durationSeconds;
    private String errorMessage;
}
