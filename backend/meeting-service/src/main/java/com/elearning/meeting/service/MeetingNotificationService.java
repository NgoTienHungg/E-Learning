package com.elearning.meeting.service;

import com.elearning.meeting.dto.response.MeetingNotificationResponse;
import com.elearning.meeting.entity.MeetingNotification;
import com.elearning.meeting.repository.MeetingNotificationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
@RequiredArgsConstructor
public class MeetingNotificationService {

    private final MeetingNotificationRepository notificationRepository;

    @Transactional(readOnly = true)
    public List<MeetingNotificationResponse> getNotifications(String userId, int size) {
        int boundedSize = Math.max(1, Math.min(size, 100));
        return notificationRepository.findByStudentIdOrderByCreatedAtDesc(userId, PageRequest.of(0, boundedSize))
                .stream()
                .map(MeetingNotificationResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public long getUnreadCount(String userId) {
        return notificationRepository.countByStudentIdAndReadFalse(userId);
    }

    @Transactional
    public void markRead(String notificationId, String userId) {
        MeetingNotification notification = notificationRepository.findByIdAndStudentId(notificationId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy thông báo"));
        notification.setRead(true);
    }
}
