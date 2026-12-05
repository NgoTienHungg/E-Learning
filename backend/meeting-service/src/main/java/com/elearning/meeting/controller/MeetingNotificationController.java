package com.elearning.meeting.controller;

import com.elearning.meeting.dto.response.MeetingNotificationResponse;
import com.elearning.meeting.service.MeetingNotificationService;
import elearning.common.dto.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/v1/meeting-notifications")
@RequiredArgsConstructor
public class MeetingNotificationController {

    private final MeetingNotificationService notificationService;

    @GetMapping
    public ApiResponse<List<MeetingNotificationResponse>> getNotifications(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "30") int size) {
        String userId = userId(jwt);
        return ApiResponse.<List<MeetingNotificationResponse>>builder()
                .code(HttpStatus.OK.value())
                .message("Lấy thông báo thành công")
                .data(notificationService.getNotifications(userId, size))
                .build();
    }

    @GetMapping("/unread-count")
    public ApiResponse<Long> getUnreadCount(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.<Long>builder()
                .code(HttpStatus.OK.value())
                .message("Lấy số thông báo chưa đọc thành công")
                .data(notificationService.getUnreadCount(userId(jwt)))
                .build();
    }

    @PatchMapping("/{notificationId}/read")
    public ApiResponse<Void> markRead(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String notificationId) {
        notificationService.markRead(notificationId, userId(jwt));
        return ApiResponse.<Void>builder()
                .code(HttpStatus.OK.value())
                .message("Đánh dấu đã đọc thành công")
                .build();
    }

    private String userId(Jwt jwt) {
        String userId = jwt == null ? null : jwt.getClaimAsString("userId");
        if (userId == null || userId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Không tìm thấy mã người dùng trong thông tin xác thực");
        }
        return userId;
    }
}
