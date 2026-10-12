package com.elearning.authservice.service;

import com.elearning.authservice.exception.AppException;
import io.minio.GetPresignedObjectUrlArgs;
import io.minio.MinioClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verifyNoInteractions;

class MinioAvatarStorageServiceTest {
    private MinioClient minioClient;
    private MinioClient minioPresignClient;
    private MinioAvatarStorageService storageService;

    @BeforeEach
    void setUp() {
        minioClient = mock(MinioClient.class);
        minioPresignClient = mock(MinioClient.class);
        storageService = new MinioAvatarStorageService(minioClient, minioPresignClient);
        ReflectionTestUtils.setField(storageService, "bucket", "test-bucket");
        ReflectionTestUtils.setField(storageService, "maxFileSize", 5 * 1024 * 1024L);
        ReflectionTestUtils.setField(storageService, "apiGatewayUrl", "http://localhost:8080");
    }

    @Test
    void rejectsFilesWhoseContentDoesNotMatchTheirImageType() {
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "avatar.png",
                "image/png",
                "not a png".getBytes());

        assertThrows(AppException.class, () -> storageService.upload(
                "6c0b05b1-6b7d-4e6f-9d98-5b5938b52143",
                file));
        verifyNoInteractions(minioClient);
    }

    @Test
    void resolvesOwnedObjectKeysToPresignedMinioUrls() throws Exception {
        String userId = "6c0b05b1-6b7d-4e6f-9d98-5b5938b52143";
        when(minioPresignClient.getPresignedObjectUrl(any(GetPresignedObjectUrlArgs.class)))
                .thenReturn("http://localhost:9000/test-bucket/avatar?signature=signed");

        String url = storageService.resolveAvatarUrl(
                userId,
                userId + "/85a11a0e-3ec3-4a11-9579-ea12e9bf24f2.png");

        assertEquals("http://localhost:9000/test-bucket/avatar?signature=signed", url);
    }

    @Test
    void leavesExternalProviderAvatarsUnchanged() {
        String googleAvatar = "https://example.com/google-avatar.png";

        assertEquals(googleAvatar, storageService.resolveAvatarUrl(
                "6c0b05b1-6b7d-4e6f-9d98-5b5938b52143",
                googleAvatar));
    }
}
