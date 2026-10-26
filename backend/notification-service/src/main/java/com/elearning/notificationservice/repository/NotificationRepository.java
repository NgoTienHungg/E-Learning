package com.elearning.notificationservice.repository;

import com.elearning.notificationservice.entity.Notification;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationRepository extends JpaRepository<Notification, String> {
    boolean existsBySourceEventId(String sourceEventId);
}
