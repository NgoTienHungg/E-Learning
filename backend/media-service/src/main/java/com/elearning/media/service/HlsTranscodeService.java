package com.elearning.media.service;

import com.elearning.media.entity.MediaFile;
import com.elearning.media.enums.FileStatus;
import com.elearning.media.kafka.dto.VideoProcessedEvent;
import com.elearning.media.kafka.producer.VideoProcessedProducer;
import com.elearning.media.repository.MediaFileRepository;
import io.minio.GetObjectArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.FileSystemUtils;
import ws.schild.jave.process.ffmpeg.DefaultFFMPEGLocator;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

@Service
@Slf4j
@RequiredArgsConstructor
public class HlsTranscodeService {

    private final MinioClient minioClient;
    private final MediaFileRepository mediaFileRepository;
    private final VideoProcessedProducer videoProcessedProducer;

    @Value("${minio.bucket}")
    private String bucket;

    public void transcodeToHls(String mediaFileId) {
        transcodeToHls(mediaFileId, null, null);
    }

    public void transcodeToHls(String mediaFileId, String lessonId, String userId) {
        log.info("Starting HLS transcode job for MediaFile ID: {}, lessonId: {}", mediaFileId, lessonId);

        MediaFile mediaFile = null;
        for (int i = 0; i < 5; i++) {
            mediaFile = mediaFileRepository.findById(mediaFileId).orElse(null);
            if (mediaFile != null) {
                break;
            }
            try {
                Thread.sleep(300);
            } catch (InterruptedException ignored) {
            }
        }

        if (mediaFile == null) {
            log.error("MediaFile with ID {} not found for transcoding after retries", mediaFileId);
            return;
        }

        mediaFile.setStatus(FileStatus.PROCESSING);
        mediaFileRepository.save(mediaFile);

        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("hls_transcode_" + mediaFile.getId());
            Path rawVideoPath = tempDir.resolve("input.mp4");
            Path hlsOutputDir = tempDir.resolve("hls_output");
            Files.createDirectories(hlsOutputDir);

            // 1. Tải file raw mp4 từ MinIO xuống local temp
            log.info("Downloading raw video {} from MinIO...", mediaFile.getFileName());
            try (InputStream stream = minioClient.getObject(
                    GetObjectArgs.builder()
                            .bucket(mediaFile.getBucket())
                            .object(mediaFile.getFileName())
                            .build())) {
                Files.copy(stream, rawVideoPath, StandardCopyOption.REPLACE_EXISTING);
            }

            // 2. Lấy đường dẫn ffmpeg binary tự động từ thư viện jave
            String ffmpegExecutable = new DefaultFFMPEGLocator().getExecutablePath();
            log.info("Using embedded FFmpeg binary: {}", ffmpegExecutable);

            // 3. Chuẩn bị lệnh cắt video HLS 10s
            String masterPlaylistName = "master.m3u8";
            Path masterPlaylistPath = hlsOutputDir.resolve(masterPlaylistName);
            Path segmentPatternPath = hlsOutputDir.resolve("segment_%03d.ts");

            List<String> command = new ArrayList<>();
            command.add(ffmpegExecutable);
            command.add("-y"); // overwrite output files
            command.add("-i");
            command.add(rawVideoPath.toAbsolutePath().toString());
            command.add("-c:v");
            command.add("libx264");
            command.add("-preset");
            command.add("veryfast");
            command.add("-c:a");
            command.add("aac");
            command.add("-b:a");
            command.add("128k");
            command.add("-hls_time");
            command.add("10"); // Cắt mỗi đoạn 10 giây
            command.add("-hls_playlist_type");
            command.add("vod");
            command.add("-hls_segment_filename");
            command.add(segmentPatternPath.toAbsolutePath().toString());
            command.add(masterPlaylistPath.toAbsolutePath().toString());

            log.info("Executing FFmpeg command: {}", String.join(" ", command));

            ProcessBuilder processBuilder = new ProcessBuilder(command);
            processBuilder.redirectErrorStream(true);
            Process process = processBuilder.start();

            // Đọc log của FFmpeg
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    log.debug("[FFmpeg] {}", line);
                }
            }

            int exitCode = process.waitFor();
            if (exitCode != 0) {
                log.error("FFmpeg process failed with exit code: {}", exitCode);
                mediaFile.setStatus(FileStatus.FAILED);
                mediaFile.setErrorMessage("FFmpeg transcode failed with exit code " + exitCode);
                mediaFileRepository.save(mediaFile);

                videoProcessedProducer.sendProcessedEvent(VideoProcessedEvent.builder()
                        .mediaId(mediaFile.getId())
                        .lessonId(lessonId)
                        .status("FAILED")
                        .errorMessage("FFmpeg transcode failed with exit code " + exitCode)
                        .userId(userId)
                        .build());
                return;
            }

            log.info("FFmpeg transcode succeeded. Uploading HLS segments to MinIO...");

            // 4. Upload toàn bộ các file sinh ra (master.m3u8 và segment_*.ts) lên MinIO
            String hlsMinioPrefix = "lesson/hls/" + mediaFile.getId();
            try (Stream<Path> fileStream = Files.list(hlsOutputDir)) {
                List<Path> hlsFiles = fileStream.toList();
                for (Path file : hlsFiles) {
                    String fileName = file.getFileName().toString();
                    String objectName = hlsMinioPrefix + "/" + fileName;
                    String contentType = fileName.endsWith(".m3u8")
                            ? "application/vnd.apple.mpegurl"
                            : "video/MP2T";

                    try (InputStream fileInputStream = Files.newInputStream(file)) {
                        minioClient.putObject(
                                PutObjectArgs.builder()
                                        .bucket(bucket)
                                        .object(objectName)
                                        .stream(fileInputStream, Files.size(file), -1)
                                        .contentType(contentType)
                                        .build());
                    }
                }
            }

            // 5. Cập nhật trạng thái thành công
            String finalMasterPath = hlsMinioPrefix + "/" + masterPlaylistName;
            mediaFile.setHlsMasterPath(finalMasterPath);
            mediaFile.setStatus(FileStatus.READY);
            mediaFileRepository.save(mediaFile);

            log.info("HLS Transcode completed successfully! Master playlist: {}", finalMasterPath);

            // 6. Bắn event Kafka thông báo hoàn thành
            videoProcessedProducer.sendProcessedEvent(VideoProcessedEvent.builder()
                    .mediaId(mediaFile.getId())
                    .lessonId(lessonId)
                    .hlsMasterPath(finalMasterPath)
                    .status("READY")
                    .userId(userId)
                    .build());

        } catch (Exception e) {
            log.error("Error during HLS transcoding for media ID {}: {}", mediaFileId, e.getMessage(), e);
            mediaFile.setStatus(FileStatus.FAILED);
            mediaFile.setErrorMessage(e.getMessage());
            mediaFileRepository.save(mediaFile);

            videoProcessedProducer.sendProcessedEvent(VideoProcessedEvent.builder()
                    .mediaId(mediaFileId)
                    .lessonId(lessonId)
                    .status("FAILED")
                    .errorMessage(e.getMessage())
                    .userId(userId)
                    .build());
        } finally {
            // 7. Luôn dọn sạch thư mục tạm trên ổ đĩa
            if (tempDir != null) {
                try {
                    FileSystemUtils.deleteRecursively(tempDir);
                    log.info("Cleaned up temporary transcode directory: {}", tempDir);
                } catch (Exception e) {
                    log.warn("Failed to delete temp directory: {}", tempDir, e);
                }
            }
        }
    }
}
