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
import org.springframework.util.StringUtils;
import ws.schild.jave.MultimediaObject;
import ws.schild.jave.info.AudioInfo;
import ws.schild.jave.info.MultimediaInfo;
import ws.schild.jave.info.VideoInfo;
import ws.schild.jave.process.ffmpeg.DefaultFFMPEGLocator;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

@Service
@Slf4j
@RequiredArgsConstructor
public class HlsTranscodeService {

    private static final String MASTER_PLAYLIST_NAME = "master.m3u8";

    private final MinioClient minioClient;
    private final MediaFileRepository mediaFileRepository;
    private final VideoProcessedProducer videoProcessedProducer;

    @Value("${minio.bucket}")
    private String bucket;

    @Value("${media.transcode.ffmpeg-threads:3}")
    private int ffmpegThreads;

    @Value("${media.transcode.ffmpeg-timeout-minutes:25}")
    private long ffmpegTimeoutMinutes;

    @Value("${media.transcode.minio-upload-concurrency:4}")
    private int minioUploadConcurrency;

    public record MediaStreamInfo(boolean h264Video, boolean aacAudio, boolean hasAudio, Integer durationSeconds) {
    }

    public void transcodeToHls(String mediaFileId) {
        transcodeToHls(mediaFileId, null, null);
    }

    public void transcodeToHls(String mediaFileId, String lessonId, String userId) {
        log.info("Starting HLS transcode job for MediaFile ID: {}, lessonId: {}", mediaFileId, lessonId);

        MediaFile mediaFile = findMediaFileWithRetry(mediaFileId);
        if (mediaFile == null) {
            log.error("MediaFile with ID {} not found for transcoding after retries", mediaFileId);
            return;
        }

        if (skipIfAlreadyReady(mediaFile, lessonId, userId)) {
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

            // 1. Tải file raw từ MinIO xuống local temp
            log.info("Downloading raw video {} from MinIO...", mediaFile.getFileName());
            try (InputStream stream = minioClient.getObject(
                    GetObjectArgs.builder()
                            .bucket(mediaFile.getBucket())
                            .object(mediaFile.getFileName())
                            .build())) {
                Files.copy(stream, rawVideoPath, StandardCopyOption.REPLACE_EXISTING);
            }

            // 2. Kiểm tra codec để chọn fast-path (-c copy) hoặc re-encode
            MediaStreamInfo streamInfo = probeMediaInfo(rawVideoPath);
            if (mediaFile.getDurationSeconds() == null && streamInfo.durationSeconds() != null) {
                mediaFile.setDurationSeconds(streamInfo.durationSeconds());
            }

            String ffmpegExecutable = new DefaultFFMPEGLocator().getExecutablePath();
            log.info("Using embedded FFmpeg binary: {} (codec: h264={}, aac={}, hasAudio={})",
                    ffmpegExecutable, streamInfo.h264Video(), streamInfo.aacAudio(), streamInfo.hasAudio());

            int exitCode;
            boolean canFastCopy = streamInfo.h264Video() && (streamInfo.aacAudio() || !streamInfo.hasAudio());
            if (canFastCopy) {
                List<String> copyCommand = buildHlsCommand(
                        ffmpegExecutable, rawVideoPath, hlsOutputDir, true, true, ffmpegThreads);
                log.info("Executing FFmpeg fast-path (-c copy): {}", String.join(" ", copyCommand));
                exitCode = runFfmpeg(copyCommand, ffmpegTimeoutMinutes);
                if (exitCode != 0) {
                    log.warn("FFmpeg fast-path (-c copy) exited with code {}. Falling back to re-encode...", exitCode);
                    cleanDirectoryContents(hlsOutputDir);
                    exitCode = runReencodeFallback(ffmpegExecutable, rawVideoPath, hlsOutputDir, streamInfo);
                }
            } else {
                exitCode = runReencodeFallback(ffmpegExecutable, rawVideoPath, hlsOutputDir, streamInfo);
            }

            if (exitCode != 0) {
                markFailedAndNotify(mediaFile, lessonId, userId,
                        "FFmpeg transcode failed with exit code " + exitCode);
                return;
            }

            log.info("FFmpeg transcode succeeded. Uploading HLS segments to MinIO...");

            // 3. Upload toàn bộ segment (.ts) song song nhẹ và master.m3u8 sau cùng
            String hlsMinioPrefix = "lesson/hls/" + mediaFile.getId();
            uploadHlsDirectoryToMinio(hlsOutputDir, hlsMinioPrefix);

            // 4. Cập nhật trạng thái thành công
            String finalMasterPath = hlsMinioPrefix + "/" + MASTER_PLAYLIST_NAME;
            mediaFile.setHlsMasterPath(finalMasterPath);
            mediaFile.setStatus(FileStatus.READY);
            mediaFile.setErrorMessage(null);
            mediaFileRepository.save(mediaFile);

            log.info("HLS Transcode completed successfully! Master playlist: {}", finalMasterPath);

            // 5. Bắn event Kafka thông báo hoàn thành
            videoProcessedProducer.sendProcessedEvent(VideoProcessedEvent.builder()
                    .mediaId(mediaFile.getId())
                    .lessonId(lessonId)
                    .hlsMasterPath(finalMasterPath)
                    .status("READY")
                    .userId(userId)
                    .build());

        } catch (Exception e) {
            log.error("Error during HLS transcoding for media ID {}: {}", mediaFileId, e.getMessage(), e);
            throw new RuntimeException("Transcode failed for media " + mediaFileId + ": " + e.getMessage(), e);
        } finally {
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

    private MediaFile findMediaFileWithRetry(String mediaFileId) {
        for (int i = 0; i < 5; i++) {
            MediaFile mediaFile = mediaFileRepository.findById(mediaFileId).orElse(null);
            if (mediaFile != null) {
                return mediaFile;
            }
            try {
                Thread.sleep(300);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
                return null;
            }
        }
        return null;
    }

    private boolean skipIfAlreadyReady(MediaFile mediaFile, String lessonId, String userId) {
        if (mediaFile.getStatus() == FileStatus.READY && StringUtils.hasText(mediaFile.getHlsMasterPath())) {
            log.info("MediaFile ID {} is already READY ({}). Skipping duplicate transcode.",
                    mediaFile.getId(), mediaFile.getHlsMasterPath());
            if (StringUtils.hasText(lessonId)) {
                videoProcessedProducer.sendProcessedEvent(VideoProcessedEvent.builder()
                        .mediaId(mediaFile.getId())
                        .lessonId(lessonId)
                        .hlsMasterPath(mediaFile.getHlsMasterPath())
                        .status("READY")
                        .userId(userId)
                        .build());
            }
            return true;
        }
        return false;
    }

    private MediaStreamInfo probeMediaInfo(Path rawVideoPath) {
        try {
            MultimediaInfo info = new MultimediaObject(rawVideoPath.toFile()).getInfo();
            VideoInfo video = info.getVideo();
            AudioInfo audio = info.getAudio();

            String videoDecoder = video != null && video.getDecoder() != null
                    ? video.getDecoder().toLowerCase(Locale.ROOT)
                    : "";
            String audioDecoder = audio != null && audio.getDecoder() != null
                    ? audio.getDecoder().toLowerCase(Locale.ROOT)
                    : "";

            boolean isH264 = videoDecoder.contains("h264");
            boolean hasAudio = audio != null;
            boolean isAac = hasAudio && audioDecoder.contains("aac");
            Integer durationSeconds = info.getDuration() > 0
                    ? (int) Math.ceil(info.getDuration() / 1000.0)
                    : null;

            return new MediaStreamInfo(isH264, isAac, hasAudio, durationSeconds);
        } catch (Exception e) {
            log.warn("Failed to probe media codec for {}, falling back to re-encode: {}",
                    rawVideoPath, e.getMessage());
            return new MediaStreamInfo(false, false, true, null);
        }
    }

    private int runReencodeFallback(String ffmpegExecutable, Path rawVideoPath, Path hlsOutputDir,
            MediaStreamInfo streamInfo) throws IOException, InterruptedException {
        boolean copyAudio = !streamInfo.hasAudio() || streamInfo.aacAudio();
        List<String> reencodeCommand = buildHlsCommand(
                ffmpegExecutable, rawVideoPath, hlsOutputDir, false, copyAudio, ffmpegThreads);
        log.info("Executing FFmpeg re-encode command: {}", String.join(" ", reencodeCommand));
        return runFfmpeg(reencodeCommand, ffmpegTimeoutMinutes);
    }

    static List<String> buildHlsCommand(String ffmpegExecutable, Path rawVideoPath, Path hlsOutputDir,
            boolean copyVideo, boolean copyAudio, int threads) {
        Path masterPlaylistPath = hlsOutputDir.resolve(MASTER_PLAYLIST_NAME);
        Path segmentPatternPath = hlsOutputDir.resolve("segment_%03d.ts");

        List<String> command = new ArrayList<>();
        command.add(ffmpegExecutable);
        command.add("-y");
        command.add("-i");
        command.add(rawVideoPath.toAbsolutePath().toString());

        if (copyVideo) {
            command.add("-c:v");
            command.add("copy");
        } else {
            command.add("-c:v");
            command.add("libx264");
            command.add("-preset");
            command.add("veryfast");
            command.add("-crf");
            command.add("23");
            if (threads > 0) {
                command.add("-threads");
                command.add(String.valueOf(threads));
            }
        }

        if (copyAudio) {
            command.add("-c:a");
            command.add("copy");
        } else {
            command.add("-c:a");
            command.add("aac");
            command.add("-b:a");
            command.add("128k");
        }

        command.add("-hls_time");
        command.add("10");
        command.add("-hls_playlist_type");
        command.add("vod");
        command.add("-hls_flags");
        command.add("independent_segments");
        command.add("-hls_segment_filename");
        command.add(segmentPatternPath.toAbsolutePath().toString());
        command.add(masterPlaylistPath.toAbsolutePath().toString());
        return command;
    }

    private int runFfmpeg(List<String> command, long timeoutMinutes) throws IOException, InterruptedException {
        ProcessBuilder processBuilder = new ProcessBuilder(command);
        processBuilder.redirectErrorStream(true);
        Process process = processBuilder.start();

        // Đọc output trên thread riêng để không block process.waitFor(timeout)
        CompletableFuture<Void> outputDrain = CompletableFuture.runAsync(() -> {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    log.debug("[FFmpeg] {}", line);
                }
            } catch (IOException e) {
                log.debug("FFmpeg output stream closed: {}", e.getMessage());
            }
        });

        boolean finished = process.waitFor(Math.max(1, timeoutMinutes), TimeUnit.MINUTES);
        if (!finished) {
            process.destroyForcibly();
            outputDrain.cancel(true);
            throw new IllegalStateException("FFmpeg transcode timed out after " + timeoutMinutes + " minutes");
        }
        outputDrain.join();
        return process.exitValue();
    }

    private void uploadHlsDirectoryToMinio(Path hlsOutputDir, String hlsMinioPrefix) throws Exception {
        List<Path> hlsFiles;
        try (Stream<Path> fileStream = Files.list(hlsOutputDir)) {
            hlsFiles = fileStream.toList();
        }

        List<Path> segmentFiles = new ArrayList<>();
        List<Path> playlistFiles = new ArrayList<>();
        for (Path file : hlsFiles) {
            if (file.getFileName().toString().endsWith(".m3u8")) {
                playlistFiles.add(file);
            } else {
                segmentFiles.add(file);
            }
        }

        int poolSize = Math.max(1, Math.min(minioUploadConcurrency, Math.max(1, segmentFiles.size())));
        ExecutorService executor = Executors.newFixedThreadPool(poolSize);
        try {
            List<CompletableFuture<Void>> futures = segmentFiles.stream()
                    .map(file -> CompletableFuture.runAsync(() -> uploadSingleHlsFile(file, hlsMinioPrefix), executor))
                    .toList();
            CompletableFuture.allOf(futures.toArray(CompletableFuture[]::new)).join();
        } finally {
            executor.shutdownNow();
        }

        // Upload master.m3u8 cuối cùng để đảm bảo toàn bộ .ts đã sẵn sàng trước khi
        // playlist xuất hiện
        for (Path playlist : playlistFiles) {
            uploadSingleHlsFile(playlist, hlsMinioPrefix);
        }
    }

    private void uploadSingleHlsFile(Path file, String hlsMinioPrefix) {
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
        } catch (Exception e) {
            throw new RuntimeException("Failed to upload HLS object " + objectName + " to MinIO", e);
        }
    }

    private void cleanDirectoryContents(Path dir) throws IOException {
        try (Stream<Path> stream = Files.list(dir)) {
            for (Path path : stream.toList()) {
                FileSystemUtils.deleteRecursively(path);
            }
        }
    }

    private void markFailedAndNotify(MediaFile mediaFile, String lessonId, String userId, String errorMessage) {
        log.error(errorMessage);
        mediaFile.setStatus(FileStatus.FAILED);
        mediaFile.setErrorMessage(errorMessage);
        mediaFileRepository.save(mediaFile);

        videoProcessedProducer.sendProcessedEvent(VideoProcessedEvent.builder()
                .mediaId(mediaFile.getId())
                .lessonId(lessonId)
                .status("FAILED")
                .errorMessage(errorMessage)
                .userId(userId)
                .build());
    }
}
