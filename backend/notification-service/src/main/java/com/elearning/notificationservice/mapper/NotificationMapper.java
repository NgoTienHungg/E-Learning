package com.elearning.notificationservice.mapper;

import com.elearning.notificationservice.entity.Notification;
import com.elearning.notificationservice.kafka.dto.OrderSagaEvent;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface NotificationMapper {
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "studentId", source = "event.studentId")
    @Mapping(target = "sourceEventId", source = "event.orderId")
    @Mapping(target = "type", constant = "EMAIL")
    @Mapping(target = "title", source = "title")
    @Mapping(target = "content", source = "content")
    @Mapping(target = "status", constant = "PENDING")
    @Mapping(target = "retryCount", constant = "0")
    Notification toPendingEnrollmentNotification(OrderSagaEvent event, String title, String content);
}
