package com.elearning.media.scheduler;

import com.elearning.media.entity.MediaFile;
import com.elearning.media.enums.FileStatus;
import com.elearning.media.kafka.dto.VideoTranscodeCommand;
import com.elearning.media.kafka.producer.VideoTranscodeProducer;
import com.elearning.media.repository.MediaFileRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

@Component
@Slf4j
@RequiredArgsConstructor
public class MediaRecoveryScheduler {

    private final MediaFileRepository mediaFileRepository;
    private final VideoTranscodeProducer videoTranscodeProducer;

    @Value("${media.transcode.stuck-timeout-minutes:15}")
    private int stuckTimeoutMinutes;

    /**
     * Chạy định kỳ mỗi 15 phút (cấu hình cron trong application.yaml, mặc định fallback 30 phút).
     * Quét các media files đang bị kẹt ở trạng thái PROCESSING quá 35 phút (do sự cố mạng/service sập)
     * và tự động trigger lại tiến trình transcode HLS từ video raw có sẵn trên MinIO.
     */
    @Scheduled(cron = "${media.recovery.cron:0 */30 * * * ?}")
    public void recoverStuckTranscodeJobs() {
        log.info("MediaRecoveryScheduler started: scanning for stuck transcode jobs (timeout: {} minutes)...",
                stuckTimeoutMinutes);

        LocalDateTime threshold = LocalDateTime.now().minusMinutes(stuckTimeoutMinutes);

        // 1. Quét các file bị kẹt ở trạng thái PROCESSING quá stuckTimeoutMinutes (35 phút theo application.yaml)
        List<MediaFile> stuckFiles = mediaFileRepository.findByStatusAndUpdatedAtBefore(FileStatus.PROCESSING,
                threshold);

        if (stuckFiles.isEmpty()) {
            log.info("MediaRecoveryScheduler finished: No stuck PROCESSING jobs found.");
            return;
        }

        log.warn("Found {} stuck video transcode job(s). Attempting auto-recovery...", stuckFiles.size());

        for (MediaFile file : stuckFiles) {
            try {
                log.info("Retrying transcode for stuck media ID: {}, file: {}", file.getId(), file.getFileName());

                // Đặt lại updated_at để tránh bị quét lặp ngay
                file.setErrorMessage("Auto-recovering stuck transcode job by MediaRecoveryScheduler");
                mediaFileRepository.save(file);

                // Gửi lại command vào Kafka để worker tiếp tục xử lý
                videoTranscodeProducer.sendTranscodeCommand(VideoTranscodeCommand.builder()
                        .mediaId(file.getId())
                        .lessonId(null)
                        .rawFilePath(file.getFileName())
                        .bucket(file.getBucket())
                        .userId(file.getUserId())
                        .build());

            } catch (Exception e) {
                log.error("Failed to re-trigger transcode for media ID {}: {}", file.getId(), e.getMessage(), e);
            }
        }

        log.info("MediaRecoveryScheduler finished: Dispatched {} recovery command(s).", stuckFiles.size());
    }
}
