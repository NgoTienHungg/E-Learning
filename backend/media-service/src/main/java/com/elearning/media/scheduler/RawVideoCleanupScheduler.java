package com.elearning.media.scheduler;

import com.elearning.media.service.MediaStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Scheduler định kỳ xóa các file raw video trên MinIO sau khi đã transcode HLS thành công
 * và hết thời gian ân hạn, đồng thời giữ lại metadata trong DB.
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class RawVideoCleanupScheduler {

    private final MediaStorageService mediaStorageService;

    @Scheduled(cron = "${media.raw-cleanup.cron:0 0 3 * * ?}")
    public void cleanupRawVideos() {
        log.info("RawVideoCleanupScheduler started: scanning for transcoded raw videos to delete...");
        try {
            int deleted = mediaStorageService.cleanupTranscodedRawVideos();
            log.info("RawVideoCleanupScheduler finished: {} raw video(s) deleted.", deleted);
        } catch (Exception e) {
            log.error("Error occurred while running RawVideoCleanupScheduler: {}", e.getMessage(), e);
        }
    }
}
