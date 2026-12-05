package com.elearning.meeting.controller;

import com.elearning.meeting.dto.request.CreateMeetingRequest;
import com.elearning.meeting.dto.request.UpdateParticipantMediaPermissionsRequest;
import com.elearning.meeting.dto.response.JoinMeetingResponse;
import com.elearning.meeting.dto.response.MeetingResponse;
import com.elearning.meeting.entity.Meeting;
import com.elearning.meeting.service.MeetingService;
import elearning.common.dto.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/v1/meetings")
@RequiredArgsConstructor
public class MeetingController {

    private final MeetingService meetingService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<MeetingResponse> createMeeting(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody @Valid CreateMeetingRequest request) {
        String role = role(jwt);
        if (!"TEACHER".equals(role)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Chỉ giảng viên được tạo cuộc họp");
        }
        return ApiResponse.<MeetingResponse>builder()
                .code(HttpStatus.CREATED.value())
                .message("Tạo lịch họp thành công")
                .data(meetingService.createMeeting(request, userId(jwt)))
                .build();
    }

    @GetMapping
    public ApiResponse<List<MeetingResponse>> getMeetings(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.<List<MeetingResponse>>builder()
                .code(HttpStatus.OK.value())
                .message("Lấy lịch họp thành công")
                .data(meetingService.getMeetings(userId(jwt), role(jwt)))
                .build();
    }

    @GetMapping("/{meetingId}")
    public ApiResponse<MeetingResponse> getMeeting(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String meetingId) {
        Meeting meeting = meetingService.getAuthorizedMeeting(meetingId, userId(jwt), role(jwt));
        return ApiResponse.<MeetingResponse>builder()
                .code(HttpStatus.OK.value())
                .message("Lấy thông tin cuộc họp thành công")
                .data(MeetingResponse.from(meeting))
                .build();
    }

    @PostMapping("/{meetingId}/join-token")
    public ApiResponse<JoinMeetingResponse> joinMeeting(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String meetingId) {
        return ApiResponse.<JoinMeetingResponse>builder()
                .code(HttpStatus.OK.value())
                .message("Cấp quyền tham gia cuộc họp thành công")
                .data(meetingService.createJoinToken(
                        meetingId, userId(jwt), role(jwt), jwt == null ? null : jwt.getClaimAsString("name")))
                .build();
    }

    @PutMapping("/{meetingId}/participants/{participantIdentity}/media-permissions")
    public ApiResponse<Void> updateParticipantMediaPermissions(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String meetingId,
            @PathVariable String participantIdentity,
            @RequestBody @Valid UpdateParticipantMediaPermissionsRequest request) {
        if (!"TEACHER".equals(role(jwt))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Chỉ giảng viên được thay đổi quyền media");
        }
        meetingService.updateParticipantMediaPermissions(
                meetingId, userId(jwt), participantIdentity, request);
        return ApiResponse.<Void>builder()
                .code(HttpStatus.OK.value())
                .message("Đã cập nhật quyền media")
                .data(null)
                .build();
    }

    private String userId(Jwt jwt) {
        String userId = jwt == null ? null : jwt.getClaimAsString("userId");
        if (userId == null || userId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Không tìm thấy mã người dùng trong thông tin xác thực");
        }
        return userId;
    }

    private String role(Jwt jwt) {
        String scope = jwt == null ? null : jwt.getClaimAsString("scope");
        if (scope == null || !scope.startsWith("ROLE_")) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Không tìm thấy vai trò người dùng trong thông tin xác thực");
        }
        return scope.substring("ROLE_".length());
    }
}
