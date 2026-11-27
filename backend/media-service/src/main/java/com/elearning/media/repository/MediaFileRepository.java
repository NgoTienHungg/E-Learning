package com.elearning.media.repository;

import com.elearning.media.entity.MediaFile;
import com.elearning.media.enums.FileStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface MediaFileRepository extends JpaRepository<MediaFile, String> {

    Optional<MediaFile> findByFileName(String fileName);

    List<MediaFile> findByFileNameIn(List<String> fileNames);

    List<MediaFile> findByStatusAndCreatedAtBefore(FileStatus status, LocalDateTime threshold);

    List<MediaFile> findByStatusAndUpdatedAtBefore(FileStatus status, LocalDateTime threshold);
}
