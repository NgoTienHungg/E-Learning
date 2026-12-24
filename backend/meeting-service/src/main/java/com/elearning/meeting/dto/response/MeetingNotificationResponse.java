package com.elearning.meeting.dto.response;

import com.elearning.meeting.entity.MeetingNotification;
import com.elearning.meeting.enums.NotificationType;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;

@Getter
@AllArgsConstructor
public class MeetingNotificationResponse {
    private final String id;
    private final String meetingId;
    private final String meetingTitle;
    private final String message;
    private final NotificationType type;
    private final boolean read;
    private final OffsetDateTime createdAt;

    public static MeetingNotificationResponse from(MeetingNotification notification) {
        return new MeetingNotificationResponse(
                notification.getId(),
                notification.getMeeting().getId(),
                notification.getMeeting().getTitle(),
                notification.getMessage(),
                notification.getType(),
                notification.isRead(),
                notification.getCreatedAt()
                        .atOffset(ZoneOffset.UTC)
                        .atZoneSameInstant(ZoneId.of("Asia/Ho_Chi_Minh"))
                        .toOffsetDateTime());
    }
}
