package com.elearning.media.entity;

import com.elearning.media.enums.FileStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "media_files", indexes = {
        @Index(name = "idx_file_name", columnList = "file_name", unique = true),
        @Index(name = "idx_status_created_at", columnList = "status, created_at"),
        @Index(name = "idx_raw_cleanup", columnList = "status, raw_deleted_at, updated_at")
})
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MediaFile {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Column(name = "file_name", nullable = false, unique = true, length = 500)
    private String fileName; // Object name trên MinIO (vd: raw-videos/uuid.mp4)

    @Column(name = "original_file_name", length = 500)
    private String originalFileName;

    @Column(name = "content_type", length = 100)
    private String contentType;

    @Column(name = "file_size")
    private Long size;

    @Column(name = "bucket", length = 100)
    private String bucket;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private FileStatus status = FileStatus.PENDING;

    @Column(name = "hls_master_path", length = 500)
    private String hlsMasterPath; // Object name của playlist HLS (vd: hls/uuid/master.m3u8)

    @Column(name = "duration_seconds")
    private Integer durationSeconds;

    @Column(name = "error_message", length = 1000)
    private String errorMessage;

    @Column(name = "user_id", length = 100)
    private String userId;

    @Column(name = "raw_deleted_at")
    private LocalDateTime rawDeletedAt;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
