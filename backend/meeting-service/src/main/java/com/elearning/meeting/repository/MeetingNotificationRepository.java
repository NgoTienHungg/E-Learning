package com.elearning.meeting.repository;

import com.elearning.meeting.entity.MeetingNotification;
import com.elearning.meeting.enums.NotificationType;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MeetingNotificationRepository extends JpaRepository<MeetingNotification, String> {

    List<MeetingNotification> findByStudentIdOrderByCreatedAtDesc(String studentId, PageRequest pageRequest);

    long countByStudentIdAndReadFalse(String studentId);

    Optional<MeetingNotification> findByIdAndStudentId(String id, String studentId);

    boolean existsByStudentIdAndMeetingIdAndType(String studentId, String meetingId, NotificationType type);
}
