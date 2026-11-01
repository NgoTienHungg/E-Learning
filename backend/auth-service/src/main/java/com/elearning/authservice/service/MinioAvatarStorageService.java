package com.elearning.authservice.service;

import com.elearning.authservice.exception.AppException;
import com.elearning.authservice.exception.ErrorCode;
import io.minio.BucketExistsArgs;
import io.minio.GetPresignedObjectUrlArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.RemoveObjectArgs;
import io.minio.errors.MinioException;
import io.minio.http.Method;
import lombok.extern.slf4j.Slf4j;
import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.util.concurrent.TimeUnit;
import java.util.UUID;

@Service
@Slf4j
public class MinioAvatarStorageService {
    private final MinioClient minioClient;
    private final MinioClient minioPresignClient;

    @Value("${minio.bucket}")
    private String bucket;

    @Value("${minio.max-file-size}")
    private long maxFileSize;

    @Value("${app.api-gateway-url}")
    private String apiGatewayUrl;

    public MinioAvatarStorageService(
            @Qualifier("minioClient") MinioClient minioClient,
            @Qualifier("minioPresignClient") MinioClient minioPresignClient) {
        this.minioClient = minioClient;
        this.minioPresignClient = minioPresignClient;
    }

    public StoredAvatar upload(String userId, MultipartFile file) {
        String contentType = validate(file);
        String extension = switch (contentType) {
            case "image/png" -> "png";
            case "image/jpeg" -> "jpg";
            case "image/webp" -> "webp";
            default -> throw new AppException(ErrorCode.INVALID_AVATAR);
        };
        String objectName = "avatars/" + userId + "/" + UUID.randomUUID() + "." + extension;

        try {
            ensureBucket();
            byte[] contents = file.getBytes();
            minioClient.putObject(PutObjectArgs.builder()
                    .bucket(bucket)
                    .object(objectName)
                    .stream(new ByteArrayInputStream(contents), contents.length, -1)
                    .contentType(contentType)
                    .build());
            return new StoredAvatar(objectName);
        } catch (MinioException | IOException | GeneralSecurityException exception) {
            log.error("Failed to store avatar for user {}", userId, exception);
            throw new AppException(ErrorCode.AVATAR_STORAGE_FAILED);
        } catch (Exception exception) {
            log.error("Failed to initialize avatar storage for user {}", userId, exception);
            throw new AppException(ErrorCode.AVATAR_STORAGE_FAILED);
        }
    }

    public String resolveAvatarUrl(String userId, String storedAvatar) {
        String objectName = ownedObjectName(userId, storedAvatar);
        if (objectName == null) {
            return storedAvatar;
        }

        try {
            return minioPresignClient.getPresignedObjectUrl(GetPresignedObjectUrlArgs.builder()
                    .method(Method.GET)
                    .bucket(bucket)
                    .object(objectName)
                    .expiry(1, TimeUnit.HOURS)
                    .build());
        } catch (Exception exception) {
            log.error("Failed to create a presigned URL for avatar {}", objectName, exception);
            throw new AppException(ErrorCode.AVATAR_STORAGE_FAILED);
        }
    }

    public void deleteIfOwnedAvatar(String userId, String storedAvatar) {
        String objectName = ownedObjectName(userId, storedAvatar);
        if (objectName == null) {
            return;
        }

        try {
            minioClient.removeObject(RemoveObjectArgs.builder()
                    .bucket(bucket)
                    .object(objectName)
                    .build());
        } catch (Exception exception) {
            log.warn("Could not remove previous avatar object {}", objectName, exception);
        }
    }

    private String ownedObjectName(String userId, String storedAvatar) {
        if (userId == null || storedAvatar == null) {
            return null;
        }

        String objectName = storedAvatar;
        String legacyPrefix = apiGatewayUrl.replaceAll("/+$", "") + "/users/avatars/";
        if (objectName.startsWith(legacyPrefix)) {
            objectName = objectName.substring(legacyPrefix.length());
        }

        boolean isNewFormat = objectName.matches("avatars/[0-9a-fA-F-]{36}/[0-9a-fA-F-]{36}\\.(png|jpg|webp)")
                && objectName.startsWith("avatars/" + userId + "/");
        boolean isLegacyFormat = objectName.matches("[0-9a-fA-F-]{36}/[0-9a-fA-F-]{36}\\.(png|jpg|webp)")
                && objectName.startsWith(userId + "/");
        if (!isNewFormat && !isLegacyFormat) {

            return null;
        }
        return objectName;
    }

    private String validate(MultipartFile file) {
        if (file == null || file.isEmpty() || file.getSize() > maxFileSize) {
            throw new AppException(ErrorCode.INVALID_AVATAR);
        }

        String contentType = file.getContentType();
        if (!"image/png".equals(contentType)
                && !"image/jpeg".equals(contentType)
                && !"image/webp".equals(contentType)) {
            throw new AppException(ErrorCode.INVALID_AVATAR);
        }

        try {
            byte[] header = file.getBytes();
            boolean validSignature = switch (contentType) {
                case "image/png" -> header.length >= 8
                        && (header[0] & 0xff) == 0x89 && header[1] == 0x50
                        && header[2] == 0x4e && header[3] == 0x47
                        && header[4] == 0x0d && header[5] == 0x0a
                        && header[6] == 0x1a && header[7] == 0x0a;
                case "image/jpeg" -> header.length >= 3
                        && (header[0] & 0xff) == 0xff && (header[1] & 0xff) == 0xd8
                        && (header[2] & 0xff) == 0xff;
                case "image/webp" -> header.length >= 12
                        && header[0] == 'R' && header[1] == 'I' && header[2] == 'F' && header[3] == 'F'
                        && header[8] == 'W' && header[9] == 'E' && header[10] == 'B' && header[11] == 'P';
                default -> false;
            };
            if (!validSignature) {
                throw new AppException(ErrorCode.INVALID_AVATAR);
            }
            return contentType;
        } catch (IOException exception) {
            throw new AppException(ErrorCode.INVALID_AVATAR);
        }
    }

    private void ensureBucket() throws Exception {
        if (!minioClient.bucketExists(BucketExistsArgs.builder().bucket(bucket).build())) {
            minioClient.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
        }
    }

    @Getter
    @AllArgsConstructor
    public static class StoredAvatar {
        private final String objectName;
    }
}
