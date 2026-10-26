package com.elearning.authservice.service;

import com.elearning.authservice.dto.request.UpdateProfileRequest;
import com.elearning.authservice.dto.response.UserResponse;
import com.elearning.authservice.entity.User;
import com.elearning.authservice.exception.AppException;
import com.elearning.authservice.exception.ErrorCode;
import com.elearning.authservice.repository.UserRepository;
import elearning.common.dto.ApiResponse;
import elearning.common.dto.MetaData;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UserService {
    private static final int MAX_PAGE_SIZE = 100;

    private final UserRepository userRepository;
    private final MinioAvatarStorageService avatarStorageService;

    @Transactional(readOnly = true)
    public ApiResponse<List<UserResponse>> getAllUsers(int page, int size) {
        if (page < 0 || size < 1) {
            throw new AppException(ErrorCode.INVALID_PAGINATION);
        }

        Page<User> users = userRepository.findAll(
                PageRequest.of(page, Math.min(size, MAX_PAGE_SIZE),
                        Sort.by(Sort.Direction.DESC, "createdAt")));
        List<UserResponse> response = users.getContent().stream()
                .map(this::toResponse)
                .toList();
        MetaData metadata = MetaData.builder()
                .currentPage(users.getNumber() + 1)
                .pageSize(users.getSize())
                .totalItems(users.getTotalElements())
                .totalPages(users.getTotalPages())
                .build();

        return ApiResponse.<List<UserResponse>>builder()
                .code(200)
                .message("Lấy danh sách người dùng thành công")
                .data(response)
                .metaData(metadata)
                .build();
    }

    @Transactional(readOnly = true)
    public UserResponse getMyProfile(String userId) {
        return toResponse(findUser(userId));
    }

    @Transactional
    public UserResponse updateMyProfile(String userId, UpdateProfileRequest request) {
        User user = findUser(userId);
        user.setFullName(request.getFullName().trim());
        return toResponse(userRepository.save(user));
    }

    @Transactional
    public UserResponse updateMyAvatar(String userId, MultipartFile file) {
        User user = findUser(userId);
        String previousAvatar = user.getAvatarUrl();
        MinioAvatarStorageService.StoredAvatar uploaded = avatarStorageService.upload(userId, file);

        try {
            user.setAvatarUrl(uploaded.getObjectName());
            User savedUser = userRepository.saveAndFlush(user);
            avatarStorageService.deleteIfOwnedAvatar(userId, previousAvatar);
            return toResponse(savedUser);
        } catch (RuntimeException exception) {
            avatarStorageService.deleteIfOwnedAvatar(userId, uploaded.getObjectName());
            throw exception;
        }
    }

    private User findUser(String userId) {
        if (!isUuid(userId)) {
            throw new AppException(ErrorCode.UNAUTHENTICATED);
        }
        return userRepository.findById(userId)
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
    }

    private boolean isUuid(String value) {
        try {
            UUID.fromString(value);
            return true;
        } catch (IllegalArgumentException | NullPointerException exception) {
            return false;
        }
    }

    private UserResponse toResponse(User user) {
        return UserResponse.builder()
                .id(user.getId())
                .username(user.getUsername())
                .fullName(user.getFullName())
                .role(user.getRole())
                .avatarUrl(avatarStorageService.resolveAvatarUrl(user.getId(), user.getAvatarUrl()))
                .accountStatus(user.getAccountStatus())
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .build();
    }
}
