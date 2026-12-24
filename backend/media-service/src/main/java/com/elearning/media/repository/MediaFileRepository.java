package com.elearning.media.repository;

import com.elearning.media.entity.MediaFile;
import com.elearning.media.enums.FileStatus;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface MediaFileRepository extends JpaRepository<MediaFile, String> {

    Optional<MediaFile> findByFileName(String fileName);

    List<MediaFile> findByFileNameIn(List<String> fileNames);

    List<MediaFile> findByStatusAndCreatedAtBefore(FileStatus status, LocalDateTime threshold);

    List<MediaFile> findByStatusAndUpdatedAtBefore(FileStatus status, LocalDateTime threshold);

    @Query("""
            SELECT m FROM MediaFile m
            WHERE m.status IN :statuses
              AND m.rawDeletedAt IS NULL
              AND m.hlsMasterPath IS NOT NULL
              AND m.fileName LIKE :rawPrefix
              AND m.updatedAt < :threshold
              AND (:afterId IS NULL OR m.id > :afterId)
            ORDER BY m.id ASC
            """)
    List<MediaFile> findReadyRawVideosForCleanup(
            @Param("statuses") Collection<FileStatus> statuses,
            @Param("rawPrefix") String rawPrefix,
            @Param("threshold") LocalDateTime threshold,
            @Param("afterId") String afterId,
            Pageable pageable);
}
