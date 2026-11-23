package com.elearning.meeting.service;

import com.elearning.meeting.client.CourseServiceFeignClient;
import com.elearning.meeting.client.CourseServiceFeignClient.CourseDetails;
import com.elearning.meeting.client.CourseServiceFeignClient.InternalApiResponse;
import com.elearning.meeting.entity.Meeting;
import com.elearning.meeting.entity.MeetingNotification;
import com.elearning.meeting.enums.MeetingStatus;
import com.elearning.meeting.enums.NotificationType;
import com.elearning.meeting.repository.MeetingNotificationRepository;
import com.elearning.meeting.repository.MeetingRepository;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Value;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Component
@RequiredArgsConstructor
@Slf4j
public class MeetingReminderScheduler {

    private final MeetingRepository meetingRepository;
    private final MeetingNotificationRepository notificationRepository;
    private final CourseServiceFeignClient courseServiceFeignClient;

    @Value("${internal.service-api-key:}")
    private String internalServiceApiKey;

    @Value("${app.time-zone:Asia/Ho_Chi_Minh}")
    private String timeZone;

    @Scheduled(cron = "0 0 0 * * *", zone = "${app.time-zone:Asia/Ho_Chi_Minh}")
    @Transactional
    public void sendDailyReminders() {
        LocalDate today = LocalDate.now(java.time.ZoneId.of(timeZone));
        LocalDateTime dayStart = today.atStartOfDay();
        LocalDateTime dayEnd = today.plusDays(1).atStartOfDay();
        List<Meeting> meetings = meetingRepository.findMeetingsForDay(
                MeetingStatus.SCHEDULED, dayStart, dayEnd);

        for (Meeting meeting : meetings) {
            InternalApiResponse<CourseDetails> response;
            try {
                response = courseServiceFeignClient.getCourseRoster(meeting.getCourseId(), internalServiceApiKey);
            } catch (FeignException exception) {
                log.error("Could not load student roster for reminder of meeting {}", meeting.getId(), exception);
                continue;
            }
            if (response == null || response.getData() == null || response.getData().getStudentIds() == null) {
                log.error("Course service returned an empty roster for meeting {}", meeting.getId());
                continue;
            }
            List<String> studentIds = response.getData().getStudentIds();
            String message = "Nhắc nhở: \"" + meeting.getTitle() + "\" sẽ diễn ra hôm nay lúc " +
                    meeting.getStartTime().toLocalTime() + ".";
            studentIds.stream().distinct()
                    .filter(studentId -> !notificationRepository.existsByStudentIdAndMeetingIdAndType(
                            studentId, meeting.getId(), NotificationType.MEETING_REMINDER))
                    .map(studentId -> MeetingNotification.builder()
                            .studentId(studentId)
                            .meeting(meeting)
                            .message(message)
                            .type(NotificationType.MEETING_REMINDER)
                            .read(false)
                            .build())
                    .forEach(notificationRepository::save);
        }
        log.info("Generated daily meeting reminders for {} meetings", meetings.size());
    }
}
