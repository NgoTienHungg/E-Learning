package com.elearning.authservice.controller;

import com.elearning.authservice.dto.request.UpdateAccountStatusRequest;
import com.elearning.authservice.dto.request.UpdateAdminPasswordRequest;
import com.elearning.authservice.dto.request.UpdateProfileRequest;
import com.elearning.authservice.dto.response.UserResponse;
import com.elearning.authservice.exception.AppException;
import com.elearning.authservice.exception.ErrorCode;
import com.elearning.authservice.service.UserService;
import elearning.common.dto.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/users")
@RequiredArgsConstructor
public class UserController {
    private final UserService userService;

    @Value("${minio.max-file-size}")
    private long maxAvatarFileSize;

    @GetMapping("/admin")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ApiResponse<List<UserResponse>> getAllUsers(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return userService.getAllUsers(page, size);
    }

    @GetMapping("/admin/{userId}")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ApiResponse<UserResponse> getAdminUser(@PathVariable String userId) {
        return ApiResponse.<UserResponse>builder()
                .code(200)
                .message("Lấy thông tin người dùng thành công")
                .data(userService.getUser(userId))
                .build();
    }

    @PatchMapping("/admin/{userId}/status")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ApiResponse<UserResponse> updateAccountStatus(
            @PathVariable String userId,
            @Valid @RequestBody UpdateAccountStatusRequest request) {
        return ApiResponse.<UserResponse>builder()
                .code(200)
                .message("Cập nhật trạng thái tài khoản thành công")
                .data(userService.updateAccountStatus(userId, request.getAccountStatus()))
                .build();
    }

    @PatchMapping("/admin/{userId}/password")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ApiResponse<UserResponse> updateAdminPassword(
            @PathVariable String userId,
            @Valid @RequestBody UpdateAdminPasswordRequest request) {
        return ApiResponse.<UserResponse>builder()
                .code(200)
                .message("Đổi mật khẩu tài khoản quản trị thành công")
                .data(userService.updateAdminPassword(userId, request.getNewPassword()))
                .build();
    }

    @GetMapping("/admin/search")
    @PreAuthorize("hasAuthority('ROLE_ADMIN')")
    public ApiResponse<List<UserResponse>> searchAdminUsers(
            @RequestParam String query,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "100") int size) {
        return userService.searchUsers(query, page, size);
    }

    @GetMapping("/me")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_TEACHER', 'ROLE_USER', 'ROLE_STUDENT')")
    public ApiResponse<UserResponse> getMyProfile(@AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.<UserResponse>builder()
                .code(200)
                .message("Lấy thông tin cá nhân thành công")
                .data(userService.getMyProfile(userId(jwt)))
                .build();
    }

    @PatchMapping("/me")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_TEACHER', 'ROLE_USER')")
    public ApiResponse<UserResponse> updateMyProfile(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody UpdateProfileRequest request) {
        return ApiResponse.<UserResponse>builder()
                .code(200)
                .message("Cập nhật thông tin cá nhân thành công")
                .data(userService.updateMyProfile(userId(jwt), request))
                .build();
    }

    @PostMapping(value = "/me/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_TEACHER', 'ROLE_USER')")
    public ApiResponse<UserResponse> updateMyAvatar(
            @AuthenticationPrincipal Jwt jwt,
            @RequestPart("file") MultipartFile file) {
        if (file.getSize() > maxAvatarFileSize) {
            throw new AppException(ErrorCode.INVALID_AVATAR);
        }
        return ApiResponse.<UserResponse>builder()
                .code(200)
                .message("Cập nhật ảnh đại diện thành công")
                .data(userService.updateMyAvatar(userId(jwt), file))
                .build();
    }

    private String userId(Jwt jwt) {
        return jwt.getClaimAsString("userId");
    }
}
