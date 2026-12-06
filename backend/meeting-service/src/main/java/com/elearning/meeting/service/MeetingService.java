package com.elearning.meeting.service;

import com.elearning.meeting.client.CourseServiceFeignClient;
import com.elearning.meeting.client.CourseServiceFeignClient.CourseDetails;
import com.elearning.meeting.client.CourseServiceFeignClient.InternalApiResponse;
import com.elearning.meeting.dto.request.CreateMeetingRequest;
import com.elearning.meeting.dto.request.UpdateParticipantMediaPermissionsRequest;
import com.elearning.meeting.dto.response.JoinMeetingResponse;
import com.elearning.meeting.dto.response.MeetingResponse;
import com.elearning.meeting.entity.Meeting;
import com.elearning.meeting.entity.MeetingNotification;
import com.elearning.meeting.enums.MeetingStatus;
import com.elearning.meeting.enums.NotificationType;
import com.elearning.meeting.repository.MeetingNotificationRepository;
import com.elearning.meeting.repository.MeetingRepository;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class MeetingService {

    private final MeetingRepository meetingRepository;
    private final MeetingNotificationRepository notificationRepository;
    private final CourseServiceFeignClient courseServiceFeignClient;
    private final LiveKitTokenService liveKitTokenService;

    @Value("${internal.service-api-key:}")
    private String internalServiceApiKey;

    @Value("${livekit.server-url}")
    private String liveKitServerUrl;

    @Transactional
    public MeetingResponse createMeeting(CreateMeetingRequest request, String teacherId) {
        CourseDetails roster = getCourseDetails(request.getCourseId());
        if (!teacherId.equals(roster.getTeacherId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Bạn không sở hữu khóa học này");
        }

        if (meetingRepository.countOverlappingMeetings(
                teacherId, request.getStartTime(), request.getEndTime(), MeetingStatus.CANCELLED) > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Lịch giảng dạy bị trùng khung giờ");
        }

        Meeting meeting = meetingRepository.save(Meeting.builder()
                .courseId(roster.getCourseId())
                .courseTitle(roster.getCourseTitle())
                .teacherId(teacherId)
                .title(request.getTitle().trim())
                .startTime(request.getStartTime())
                .endTime(request.getEndTime())
                .roomName("meeting-" + UUID.randomUUID().toString().replace("-", ""))
                .status(MeetingStatus.SCHEDULED)
                .build());

        List<String> studentIds = roster.getStudentIds() == null ? List.of() : roster.getStudentIds();
        if (!studentIds.isEmpty()) {
            String message = "Lịch học \"" + meeting.getTitle() + "\" của khóa \"" +
                    meeting.getCourseTitle() + "\" đã được tạo.";
            notificationRepository.saveAll(studentIds.stream()
                    .distinct()
                    .map(studentId -> createNotification(studentId, meeting, message, NotificationType.MEETING_CREATED))
                    .toList());
        }

        return MeetingResponse.from(meeting);
    }

    @Transactional(readOnly = true)
    public List<MeetingResponse> getMeetings(String userId, String role) {
        List<Meeting> meetings;
        if ("TEACHER".equals(role)) {
            meetings = meetingRepository.findByTeacherIdOrderByStartTimeAsc(userId);
        } else if ("USER".equals(role) || "STUDENT".equals(role)) {
            List<String> courseIds = getStudentCourseIds(userId);
            meetings = courseIds.isEmpty()
                    ? List.of()
                    : meetingRepository.findByCourseIdInOrderByStartTimeAsc(courseIds);
        } else {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Vai trò không được phép xem lịch học");
        }
        return meetings.stream().map(MeetingResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public Meeting getAuthorizedMeeting(String meetingId, String userId, String role) {
        Meeting meeting = meetingRepository.findById(meetingId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy cuộc họp"));
        authorizeParticipant(meeting, userId, role);
        return meeting;
    }

    @Transactional(readOnly = true)
    public JoinMeetingResponse createJoinToken(String meetingId, String userId, String role, String displayName) {
        Meeting meeting = getAuthorizedMeeting(meetingId, userId, role);
        if (meeting.getStatus() != MeetingStatus.SCHEDULED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Cuộc họp đã bị hủy");
        }
        if (liveKitServerUrl == null || liveKitServerUrl.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Chưa cấu hình địa chỉ LiveKit");
        }

        boolean moderator = "TEACHER".equals(role);
        String participantName = displayName == null || displayName.isBlank()
                ? ("TEACHER".equals(role) ? "Giảng viên" : "Học viên")
                : displayName.trim();
        String token = liveKitTokenService.createToken(
                meeting.getRoomName(), userId, participantName, moderator);
        return new JoinMeetingResponse(liveKitServerUrl, meeting.getRoomName(), participantName, token);
    }

    public void updateParticipantMediaPermissions(
            String meetingId,
            String teacherId,
            String participantIdentity,
            UpdateParticipantMediaPermissionsRequest request) {
        Meeting meeting = getAuthorizedMeeting(meetingId, teacherId, "TEACHER");
        if (teacherId.equals(participantIdentity)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Giảng viên không thể thay đổi quyền media của chính mình");
        }
        liveKitTokenService.setParticipantPermission(
                meeting.getRoomName(),
                participantIdentity,
                request.getCanPublishMicrophone(),
                request.getCanPublishCamera());
    }

    @Transactional
    public MeetingNotification createNotification(
            String studentId, Meeting meeting, String message, NotificationType type) {
        return MeetingNotification.builder()
                .studentId(studentId)
                .meeting(meeting)
                .message(message)
                .type(type)
                .read(false)
                .build();
    }

    private void authorizeParticipant(Meeting meeting, String userId, String role) {
        if ("TEACHER".equals(role)) {
            if (!meeting.getTeacherId().equals(userId)) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Bạn không phải giảng viên của cuộc họp này");
            }
            return;
        }
        if ("USER".equals(role) || "STUDENT".equals(role)) {
            if (!getStudentCourseIds(userId).contains(meeting.getCourseId())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Bạn chưa đăng ký khóa học này");
            }
            return;
        }
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Vai trò không được phép tham gia cuộc họp");
    }

    private CourseDetails getCourseDetails(String courseId) {
        try {
            InternalApiResponse<CourseDetails> response =
                    courseServiceFeignClient.getCourseRoster(courseId, internalServiceApiKey);
            if (response == null || response.getData() == null) {
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Dịch vụ khóa học không trả về danh sách lớp học");
            }
            return response.getData();
        } catch (FeignException exception) {
            throw courseServiceFailure(exception);
        }
    }

    private List<String> getStudentCourseIds(String studentId) {
        try {
            InternalApiResponse<List<String>> response =
                    courseServiceFeignClient.getStudentCourseIds(studentId, internalServiceApiKey);
            if (response == null || response.getData() == null) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_GATEWAY, "Dịch vụ khóa học không trả về danh sách khóa học");
            }
            return response.getData();
        } catch (FeignException exception) {
            throw courseServiceFailure(exception);
        }
    }

    private ResponseStatusException courseServiceFailure(FeignException exception) {
        log.error("Course service request failed with status {}", exception.status(), exception);
        HttpStatus status = exception.status() == HttpStatus.NOT_FOUND.value()
                ? HttpStatus.NOT_FOUND
                : HttpStatus.BAD_GATEWAY;
        String message = status == HttpStatus.NOT_FOUND
                ? "Không tìm thấy khóa học hoặc học viên"
                : "Dịch vụ khóa học hiện không khả dụng";
        return new ResponseStatusException(status, message, exception);
    }
}
