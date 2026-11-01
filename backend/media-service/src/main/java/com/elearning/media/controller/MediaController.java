package com.elearning.media.controller;

import com.elearning.media.dto.request.ConfirmFileRequest;
import com.elearning.media.dto.response.MediaResponse;
import com.elearning.media.service.MediaStorageService;
import elearning.common.dto.ApiResponse;
import io.minio.StatObjectResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/media")
@RequiredArgsConstructor
public class MediaController {

        private final MediaStorageService mediaStorageService;

        @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
        public ApiResponse<MediaResponse> uploadFile(
                        @RequestParam("file") MultipartFile file,
                        @RequestParam(value = "folder", required = false) String folder,
                        @RequestHeader(value = "X-User-Id", required = false) String userId) {

                MediaResponse response = mediaStorageService.uploadFile(file, folder, userId);
                return ApiResponse.<MediaResponse>builder()
                                .code(200)
                                .message("File uploaded successfully (status: PENDING)")
                                .data(response)
                                .build();
        }

        @PostMapping(value = "/upload-video", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
        public ApiResponse<MediaResponse> uploadVideoForHls(
                        @RequestParam("file") MultipartFile file,
                        @RequestParam(value = "lessonId", required = false) String lessonId,
                        @RequestHeader(value = "X-User-Id", required = false) String userId) {

                MediaResponse response = mediaStorageService.uploadVideoForHls(file, userId, lessonId);
                return ApiResponse.<MediaResponse>builder()
                                .code(200)
                                .message("Video uploaded and transcoding command sent to Kafka")
                                .data(response)
                                .build();
        }

        @GetMapping("/status/{mediaId}")
        public ApiResponse<MediaResponse> getMediaStatus(@PathVariable String mediaId) {
                MediaResponse response = mediaStorageService.getMediaStatus(mediaId);
                return ApiResponse.<MediaResponse>builder()
                                .code(200)
                                .message("Media status retrieved successfully")
                                .data(response)
                                .build();
        }

        @GetMapping(value = { "/hls/{mediaId}/{fileName}", "/lesson/hls/{mediaId}/{fileName}" })
        public ResponseEntity<Resource> streamHlsFile(
                        @PathVariable String mediaId,
                        @PathVariable String fileName) {

                Resource resource;
                try {
                        resource = mediaStorageService.downloadFile("lesson/hls/" + mediaId + "/" + fileName);
                } catch (Exception e) {
                        resource = mediaStorageService.downloadFile("hls/" + mediaId + "/" + fileName);
                }

                String contentType = fileName.endsWith(".m3u8")
                                ? "application/vnd.apple.mpegurl"
                                : "video/MP2T";

                return ResponseEntity.ok()
                                .contentType(MediaType.parseMediaType(contentType))
                                .header(HttpHeaders.CACHE_CONTROL, "max-age=86400, public")
                                .body(resource);
        }

        @PostMapping(value = "/upload-multiple", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
        public ApiResponse<List<MediaResponse>> uploadMultipleFiles(
                        @RequestParam("files") List<MultipartFile> files,
                        @RequestParam(value = "folder", required = false) String folder,
                        @RequestHeader(value = "X-User-Id", required = false) String userId) {

                List<MediaResponse> responses = mediaStorageService.uploadMultipleFiles(files, folder, userId);
                return ApiResponse.<List<MediaResponse>>builder()
                                .code(200)
                                .message("Files uploaded successfully (status: PENDING)")
                                .data(responses)
                                .build();
        }

        @PutMapping("/confirm")
        public ApiResponse<List<String>> confirmFiles(@RequestBody @Valid ConfirmFileRequest request) {
                List<String> confirmed = mediaStorageService.confirmFiles(request.getFileNames());
                return ApiResponse.<List<String>>builder()
                                .code(200)
                                .message("Files confirmed successfully")
                                .data(confirmed)
                                .build();
        }

        @PutMapping("/confirm-single")
        public ApiResponse<Boolean> confirmSingleFile(@RequestParam("objectName") String objectName) {
                boolean success = mediaStorageService.confirmFile(objectName);
                return ApiResponse.<Boolean>builder()
                                .code(200)
                                .message(success ? "File confirmed successfully"
                                                : "File not found or already confirmed")
                                .data(success)
                                .build();
        }

        @GetMapping("/presigned-url")
        public ApiResponse<String> getPresignedUrl(
                        @RequestParam("objectName") String objectName,
                        @RequestParam(value = "expiry", defaultValue = "86400") int expiry) {

                String url = mediaStorageService.getPresignedUrl(objectName, expiry);
                return ApiResponse.<String>builder()
                                .code(200)
                                .message("Presigned URL generated successfully")
                                .data(url)
                                .build();
        }

        @DeleteMapping("/delete")
        public ApiResponse<Void> deleteFile(@RequestParam("objectName") String objectName) {
                mediaStorageService.deleteFile(objectName);
                return ApiResponse.<Void>builder()
                                .code(200)
                                .message("File deleted successfully")
                                .build();
        }

        @GetMapping("/download")
        public ResponseEntity<Resource> downloadFile(@RequestParam("objectName") String objectName) {
                StatObjectResponse stat = mediaStorageService.getFileStat(objectName);
                Resource resource = mediaStorageService.downloadFile(objectName);

                String filename = objectName.contains("/")
                                ? objectName.substring(objectName.lastIndexOf("/") + 1)
                                : objectName;

                return ResponseEntity.ok()
                                .contentType(MediaType.parseMediaType(stat.contentType()))
                                .contentLength(stat.size())
                                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                                .body(resource);
        }

        @PostMapping("/trigger-cleanup")
        public ApiResponse<Integer> triggerCleanup() {
                int deleted = mediaStorageService.cleanupOrphanPendingFiles();
                return ApiResponse.<Integer>builder()
                                .code(200)
                                .message("Orphan files cleanup triggered successfully")
                                .data(deleted)
                                .build();
        }
}
