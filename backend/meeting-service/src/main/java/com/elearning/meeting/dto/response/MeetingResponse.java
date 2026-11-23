package com.elearning.meeting.dto.response;

import com.elearning.meeting.entity.Meeting;
import com.elearning.meeting.enums.MeetingStatus;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.LocalDateTime;

@Getter
@AllArgsConstructor
public class MeetingResponse {
    private final String id;
    private final String courseId;
    private final String courseTitle;
    private final String teacherId;
    private final String title;
    private final LocalDateTime startTime;
    private final LocalDateTime endTime;
    private final String roomName;
    private final MeetingStatus status;

    public static MeetingResponse from(Meeting meeting) {
        return new MeetingResponse(
                meeting.getId(),
                meeting.getCourseId(),
                meeting.getCourseTitle(),
                meeting.getTeacherId(),
                meeting.getTitle(),
                meeting.getStartTime(),
                meeting.getEndTime(),
                meeting.getRoomName(),
                meeting.getStatus());
    }
}
