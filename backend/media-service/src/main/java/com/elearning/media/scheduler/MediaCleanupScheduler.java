package com.elearning.media.scheduler;

import com.elearning.media.service.MediaStorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@Slf4j
@RequiredArgsConstructor
public class MediaCleanupScheduler {

    private final MediaStorageService mediaStorageService;

    // Chạy định kỳ theo cấu hình cron trong application.yaml (mặc định mỗi giờ một lần)
    @Scheduled(cron = "${media.cleanup.cron:0 0 * * * ?}")
    public void runCleanup() {
        log.info("MediaCleanupScheduler started: scanning for orphan PENDING files...");
        try {
            int deleted = mediaStorageService.cleanupOrphanPendingFiles();
            log.info("MediaCleanupScheduler finished: {} file(s) deleted.", deleted);
        } catch (Exception e) {
            log.error("Error occurred while running MediaCleanupScheduler: {}", e.getMessage(), e);
        }
    }
}
