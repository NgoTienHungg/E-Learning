package com.elearning.media.service;

import com.elearning.media.dto.response.MediaResponse;
import com.elearning.media.entity.MediaFile;
import com.elearning.media.enums.FileStatus;
import com.elearning.media.exception.AppException;
import com.elearning.media.exception.ErrorCode;
import com.elearning.media.kafka.dto.VideoTranscodeCommand;
import com.elearning.media.kafka.producer.VideoTranscodeProducer;
import com.elearning.media.repository.MediaFileRepository;
import io.minio.*;
import io.minio.http.Method;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.InputStreamResource;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

@Service
@Slf4j
public class MediaStorageService {

    private final MinioClient minioClient;
    private final MinioClient minioPresignClient;
    private final MediaFileRepository mediaFileRepository;
    private final VideoTranscodeProducer videoTranscodeProducer;

    @Value("${minio.bucket}")
    private String bucket;

    @Value("${minio.public-endpoint}")
    private String publicEndpoint;

    @Value("${media.cleanup.pending-ttl-hours:24}")
    private int pendingTtlHours;

    @Value("${media.raw-cleanup.retention-days:7}")
    private int rawRetentionDays;

    @Value("${media.raw-cleanup.batch-size:100}")
    private int rawCleanupBatchSize;

    private volatile boolean bucketPolicyApplied = false;

    public MediaStorageService(
            @Qualifier("minioClient") MinioClient minioClient,
            @Qualifier("minioPresignClient") MinioClient minioPresignClient,
            MediaFileRepository mediaFileRepository,
            VideoTranscodeProducer videoTranscodeProducer) {
        this.minioClient = minioClient;
        this.minioPresignClient = minioPresignClient;
        this.mediaFileRepository = mediaFileRepository;
        this.videoTranscodeProducer = videoTranscodeProducer;
    }

    @Transactional
    public MediaResponse uploadFile(MultipartFile file, String customFolder, String userId) {
        if (file == null || file.isEmpty()) {
            throw new AppException(ErrorCode.FILE_EMPTY);
        }

        try {
            ensureBucket();

            String originalFilename = file.getOriginalFilename();
            String contentType = file.getContentType();
            if (!StringUtils.hasText(contentType)) {
                contentType = "application/octet-stream";
            }

            String folder = resolveFolder(contentType, customFolder);
            String extension = extractExtension(originalFilename);
            String uniqueName = UUID.randomUUID().toString() + (extension.isEmpty() ? "" : "." + extension);
            String objectName = folder + "/" + uniqueName;

            // 1. Lưu file lên MinIO
            try (InputStream inputStream = file.getInputStream()) {
                minioClient.putObject(
                        PutObjectArgs.builder()
                                .bucket(bucket)
                                .object(objectName)
                                .stream(inputStream, file.getSize(), -1)
                                .contentType(contentType)
                                .build());
            }

            // 2. Lưu metadata vào DB với trạng thái READY sau khi upload MinIO thành công
            MediaFile mediaFile = MediaFile.builder()
                    .fileName(objectName)
                    .originalFileName(originalFilename)
                    .contentType(contentType)
                    .size(file.getSize())
                    .bucket(bucket)
                    .status(FileStatus.READY)
                    .userId(userId)
                    .build();

            mediaFile = mediaFileRepository.save(mediaFile);

            String url = isPublicFolder(folder)
                    ? buildPublicUrl(objectName)
                    : getPresignedUrl(objectName, 7 * 24 * 3600); // 7 ngày

            return MediaResponse.builder()
                    .id(mediaFile.getId())
                    .fileName(objectName)
                    .originalFileName(originalFilename)
                    .contentType(contentType)
                    .size(file.getSize())
                    .url(url)
                    .bucket(bucket)
                    .status(mediaFile.getStatus())
                    .build();

        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            log.error("Failed to upload file to MinIO: {}", e.getMessage(), e);
            throw new AppException(ErrorCode.FILE_STORAGE_FAILED);
        }
    }

    public MediaResponse uploadVideoForHls(MultipartFile file, String userId) {
        return uploadVideoForHls(file, userId, null);
    }

    public MediaResponse uploadVideoForHls(MultipartFile file, String userId, String lessonId) {
        if (file == null || file.isEmpty()) {
            throw new AppException(ErrorCode.FILE_EMPTY);
        }

        String originalFilename = file.getOriginalFilename();
        String contentType = file.getContentType();
        String extension = extractExtension(originalFilename);

        boolean isVideo = (contentType != null && contentType.startsWith("video/"))
                || List.of("mp4", "mkv", "mov", "avi", "webm", "flv", "m4v").contains(extension);
        if (!isVideo) {
            throw new AppException(ErrorCode.INVALID_FILE_TYPE);
        }
        if (contentType == null || !contentType.startsWith("video/")) {
            contentType = "video/mp4";
        }

        try {
            ensureBucket();

            String uniqueName = UUID.randomUUID().toString() + (extension.isEmpty() ? ".mp4" : "." + extension);
            String rawObjectName = "raw-videos/" + uniqueName;

            // 1. Lưu video gốc vào MinIO
            try (InputStream inputStream = file.getInputStream()) {
                minioClient.putObject(
                        PutObjectArgs.builder()
                                .bucket(bucket)
                                .object(rawObjectName)
                                .stream(inputStream, file.getSize(), -1)
                                .contentType(contentType)
                                .build());
            }

            // 2. Lưu vào DB với trạng thái PROCESSING và commit ngay (saveAndFlush)
            MediaFile mediaFile = MediaFile.builder()
                    .fileName(rawObjectName)
                    .originalFileName(originalFilename)
                    .contentType(contentType)
                    .size(file.getSize())
                    .bucket(bucket)
                    .status(FileStatus.PROCESSING)
                    .userId(userId)
                    .build();

            mediaFile = mediaFileRepository.saveAndFlush(mediaFile);

            // 3. Bắn event vào Kafka để worker xử lý HLS ngầm
            videoTranscodeProducer.sendTranscodeCommand(VideoTranscodeCommand.builder()
                    .mediaId(mediaFile.getId())
                    .lessonId(lessonId)
                    .rawFilePath(rawObjectName)
                    .bucket(bucket)
                    .userId(userId)
                    .build());

            return MediaResponse.builder()
                    .id(mediaFile.getId())
                    .fileName(rawObjectName)
                    .originalFileName(originalFilename)
                    .contentType(contentType)
                    .size(file.getSize())
                    .bucket(bucket)
                    .status(FileStatus.PROCESSING)
                    .build();

        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            log.error("Failed to upload video for HLS: {}", e.getMessage(), e);
            throw new AppException(ErrorCode.FILE_STORAGE_FAILED);
        }
    }

    public MediaResponse getMediaStatus(String mediaId) {
        MediaFile mediaFile = mediaFileRepository.findById(mediaId)
                .orElseThrow(() -> new AppException(ErrorCode.FILE_NOT_FOUND));

        String hlsUrl = null;
        if (mediaFile.getHlsMasterPath() != null) {
            try {
                hlsUrl = getPresignedUrl(mediaFile.getHlsMasterPath(), 24 * 3600); // 24 giờ
            } catch (Exception e) {
                log.warn("Could not generate presigned URL for HLS master path: {}", mediaFile.getHlsMasterPath());
            }
        }

        return MediaResponse.builder()
                .id(mediaFile.getId())
                .fileName(mediaFile.getFileName())
                .originalFileName(mediaFile.getOriginalFileName())
                .contentType(mediaFile.getContentType())
                .size(mediaFile.getSize() != null ? mediaFile.getSize() : 0)
                .bucket(mediaFile.getBucket())
                .status(mediaFile.getStatus())
                .hlsMasterPath(mediaFile.getHlsMasterPath())
                .hlsMasterUrl(hlsUrl)
                .durationSeconds(mediaFile.getDurationSeconds())
                .errorMessage(mediaFile.getErrorMessage())
                .build();
    }

    public List<MediaResponse> uploadMultipleFiles(List<MultipartFile> files, String customFolder, String userId) {
        if (files == null || files.isEmpty()) {
            throw new AppException(ErrorCode.FILE_EMPTY);
        }

        List<MediaResponse> responses = new ArrayList<>();
        for (MultipartFile file : files) {
            if (file != null && !file.isEmpty()) {
                responses.add(uploadFile(file, customFolder, userId));
            }
        }
        return responses;
    }

    @Transactional
    public List<String> confirmFiles(List<String> fileNames) {
        if (fileNames == null || fileNames.isEmpty()) {
            return List.of();
        }

        List<MediaFile> files = mediaFileRepository.findByFileNameIn(fileNames);
        List<String> confirmedList = new ArrayList<>();

        for (MediaFile file : files) {
            if (file.getStatus() == FileStatus.PENDING || file.getStatus() == FileStatus.READY) {
                file.setStatus(FileStatus.CONFIRMED);
                confirmedList.add(file.getFileName());
            }
        }

        mediaFileRepository.saveAll(files);
        log.info("Confirmed {} file(s) successfully.", confirmedList.size());
        return confirmedList;
    }

    @Transactional
    public boolean confirmFile(String fileName) {
        return mediaFileRepository.findByFileName(fileName)
                .map(file -> {
                    file.setStatus(FileStatus.CONFIRMED);
                    mediaFileRepository.save(file);
                    log.info("File '{}' confirmed successfully.", fileName);
                    return true;
                }).orElse(false);
    }

    public String getPresignedUrl(String objectName, int expiryInSeconds) {
        try {
            return minioPresignClient.getPresignedObjectUrl(
                    GetPresignedObjectUrlArgs.builder()
                            .method(Method.GET)
                            .bucket(bucket)
                            .object(objectName)
                            .expiry(Math.max(expiryInSeconds, 60), TimeUnit.SECONDS)
                            .build());
        } catch (Exception e) {
            log.error("Failed to get presigned URL for {}: {}", objectName, e.getMessage(), e);
            throw new AppException(ErrorCode.PRESIGNED_URL_FAILED);
        }
    }

    @Transactional
    public void deleteFile(String objectName) {
        try {
            minioClient.removeObject(
                    RemoveObjectArgs.builder()
                            .bucket(bucket)
                            .object(objectName)
                            .build());

            mediaFileRepository.findByFileName(objectName)
                    .ifPresent(mediaFileRepository::delete);

            log.info("Deleted file '{}' from storage and database.", objectName);
        } catch (Exception e) {
            log.error("Failed to delete file {} from MinIO: {}", objectName, e.getMessage(), e);
            throw new AppException(ErrorCode.FILE_DELETE_FAILED);
        }
    }

    public StatObjectResponse getFileStat(String objectName) {
        try {
            return minioClient.statObject(
                    StatObjectArgs.builder()
                            .bucket(bucket)
                            .object(objectName)
                            .build());
        } catch (Exception e) {
            log.error("File not found in MinIO {}: {}", objectName, e.getMessage());
            throw new AppException(ErrorCode.FILE_NOT_FOUND);
        }
    }

    public Resource downloadFile(String objectName) {
        try {
            InputStream inputStream = minioClient.getObject(
                    GetObjectArgs.builder()
                            .bucket(bucket)
                            .object(objectName)
                            .build());
            return new InputStreamResource(inputStream);
        } catch (Exception e) {
            log.error("Failed to download file {} from MinIO: {}", objectName, e.getMessage(), e);
            throw new AppException(ErrorCode.FILE_NOT_FOUND);
        }
    }

    @Transactional
    public int cleanupOrphanPendingFiles() {
        LocalDateTime threshold = LocalDateTime.now().minusHours(pendingTtlHours);
        List<MediaFile> orphanFiles = mediaFileRepository.findByStatusAndCreatedAtBefore(FileStatus.PENDING, threshold);

        if (orphanFiles.isEmpty()) {
            return 0;
        }

        log.info("Starting cleanup of {} orphan pending file(s) created before {}.", orphanFiles.size(), threshold);
        int deletedCount = 0;

        for (MediaFile file : orphanFiles) {
            try {
                // Xoá file trên MinIO
                minioClient.removeObject(
                        RemoveObjectArgs.builder()
                                .bucket(file.getBucket())
                                .object(file.getFileName())
                                .build());
                // Xoá bản ghi DB
                mediaFileRepository.delete(file);
                deletedCount++;
                log.info("Cleaned up orphan file: {}", file.getFileName());
            } catch (Exception e) {
                log.error("Failed to cleanup orphan file {}: {}", file.getFileName(), e.getMessage());
            }
        }

        log.info("Completed orphan cleanup job. Successfully deleted {} file(s).", deletedCount);
        return deletedCount;
    }

    /**
     * Xóa file video gốc (raw-videos/...) trên MinIO cho các video đã transcode HLS thành công
     * và đã qua thời gian ân hạn, nhưng vẫn giữ lại bản ghi metadata trong DB.
     */
    public int cleanupTranscodedRawVideos() {
        LocalDateTime threshold = LocalDateTime.now().minusDays(Math.max(0, rawRetentionDays));
        int batchSize = Math.max(1, rawCleanupBatchSize);
        List<FileStatus> eligibleStatuses = List.of(FileStatus.READY, FileStatus.CONFIRMED);

        int deletedCount = 0;
        String afterId = null;

        while (true) {
            List<MediaFile> batch = mediaFileRepository.findReadyRawVideosForCleanup(
                    eligibleStatuses,
                    "raw-videos/%",
                    threshold,
                    afterId,
                    PageRequest.of(0, batchSize));

            if (batch.isEmpty()) {
                break;
            }

            for (MediaFile file : batch) {
                afterId = file.getId();
                if (!StringUtils.hasText(file.getHlsMasterPath())) {
                    continue;
                }

                String targetBucket = StringUtils.hasText(file.getBucket()) ? file.getBucket() : bucket;
                try {
                    // Xác nhận master.m3u8 vẫn tồn tại trên MinIO trước khi xóa bản gốc
                    minioClient.statObject(
                            StatObjectArgs.builder()
                                    .bucket(targetBucket)
                                    .object(file.getHlsMasterPath())
                                    .build());

                    minioClient.removeObject(
                            RemoveObjectArgs.builder()
                                    .bucket(targetBucket)
                                    .object(file.getFileName())
                                    .build());

                    file.setRawDeletedAt(LocalDateTime.now());
                    mediaFileRepository.save(file);
                    deletedCount++;
                    log.info("Deleted raw video {} for mediaId={}", file.getFileName(), file.getId());
                } catch (Exception e) {
                    log.warn("Skipped raw video cleanup for mediaId={} ({}): {}",
                            file.getId(), file.getFileName(), e.getMessage());
                }
            }

            if (batch.size() < batchSize) {
                break;
            }
        }

        return deletedCount;
    }

    private void ensureBucket() throws Exception {
        boolean found = minioClient.bucketExists(BucketExistsArgs.builder().bucket(bucket).build());
        if (!found) {
            minioClient.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
            log.info("Bucket '{}' created successfully in MinIO.", bucket);
        }
        if (!bucketPolicyApplied) {
            String policy = """
                    {
                      "Version": "2012-10-17",
                      "Statement": [
                        {
                          "Effect": "Allow",
                          "Principal": {"AWS": ["*"]},
                          "Action": ["s3:GetObject"],
                          "Resource": [
                            "arn:aws:s3:::%s/courses/*",
                            "arn:aws:s3:::%s/avatars/*",
                            "arn:aws:s3:::%s/images/*"
                          ]
                        }
                      ]
                    }
                    """.formatted(bucket, bucket, bucket);
            minioClient.setBucketPolicy(
                    SetBucketPolicyArgs.builder().bucket(bucket).config(policy).build()
            );
            bucketPolicyApplied = true;
        }
    }
    private boolean isPublicFolder(String folder) {
        return "courses".equalsIgnoreCase(folder)
                || "avatars".equalsIgnoreCase(folder)
                || "images".equalsIgnoreCase(folder);
    }

    private String buildPublicUrl(String objectName) {
        String base = publicEndpoint.endsWith("/")
                ? publicEndpoint.substring(0, publicEndpoint.length() - 1)
                : publicEndpoint;
        return base + "/" + bucket + "/" + objectName;
    }

    private String resolveFolder(String contentType, String customFolder) {
        if (StringUtils.hasText(customFolder)) {
            return customFolder.replaceAll("^/+|/+$", "");
        }
        if (contentType.startsWith("image/")) {
            return "images";
        } else if (contentType.startsWith("video/")) {
            return "videos";
        } else if (contentType.startsWith("audio/")) {
            return "audios";
        } else if (contentType.equals("application/pdf")
                || contentType.contains("word")
                || contentType.contains("document")
                || contentType.contains("sheet")
                || contentType.contains("presentation")) {
            return "documents";
        }
        return "others";
    }

    private String extractExtension(String filename) {
        if (!StringUtils.hasText(filename) || !filename.contains(".")) {
            return "";
        }
        return filename.substring(filename.lastIndexOf(".") + 1).toLowerCase();
    }
}
