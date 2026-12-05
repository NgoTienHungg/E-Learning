package com.elearning.authservice.service;

import com.elearning.authservice.dto.request.UpdateProfileRequest;
import com.elearning.authservice.dto.response.StudentNameResponse;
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
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UserService {
    private static final int MAX_PAGE_SIZE = 100;

    private final UserRepository userRepository;
    private final MinioAvatarStorageService avatarStorageService;
    private final PasswordEncoder passwordEncoder;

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

    @Transactional(readOnly = true)
    public UserResponse getUser(String userId) {
        return toResponse(findUser(userId), false);
    }

    @Transactional(readOnly = true)
    public List<StudentNameResponse> getStudentNames(List<String> userIds) {
        if (userIds == null || userIds.isEmpty() || userIds.size() > 100
                || userIds.stream().anyMatch(id -> id == null || id.isBlank())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Vui lòng cung cấp từ 1 đến 100 mã học viên");
        }

        return userRepository.findAllByIdIn(Set.copyOf(userIds)).stream()
                .filter(user -> "USER".equals(user.getRole()) || "STUDENT".equals(user.getRole()))
                .map(user -> new StudentNameResponse(user.getId(), user.getFullName()))
                .toList();
    }

    @Transactional
    public UserResponse updateAccountStatus(String userId, String accountStatus) {
        if (!"ACTIVE".equals(accountStatus) && !"LOCKED".equals(accountStatus)) {
            throw new AppException(ErrorCode.INVALID_REQUEST);
        }

        User user = findUser(userId);
        if ("ADMIN".equals(user.getRole()) && "LOCKED".equals(accountStatus)) {
            throw new AppException(ErrorCode.ADMIN_ACCOUNT_CANNOT_BE_LOCKED);
        }
        user.setAccountStatus(accountStatus);
        return toResponse(userRepository.save(user), false);
    }

    @Transactional
    public UserResponse updateAdminPassword(String userId, String newPassword) {
        User user = findUser(userId);
        if (!"ADMIN".equals(user.getRole())) {
            throw new AppException(ErrorCode.INVALID_REQUEST);
        }

        user.setPassword(passwordEncoder.encode(newPassword));
        return toResponse(userRepository.save(user), false);
    }

    @Transactional(readOnly = true)
    public ApiResponse<List<UserResponse>> searchUsers(String query, int page, int size) {
        String keyword = query == null ? "" : query.trim();
        if (keyword.length() < 2) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Từ khóa tìm kiếm phải có ít nhất 2 ký tự");
        }
        if (page < 0 || size < 1) {
            throw new AppException(ErrorCode.INVALID_PAGINATION);
        }

        Page<User> users = userRepository.findByFullNameContainingIgnoreCaseOrUsernameContainingIgnoreCase(
                keyword, keyword,
                PageRequest.of(page, Math.min(size, MAX_PAGE_SIZE), Sort.by(Sort.Direction.ASC, "fullName")));
        List<UserResponse> response = users.getContent().stream()
                .map(user -> toResponse(user, false))
                .toList();
        MetaData metadata = MetaData.builder()
                .currentPage(users.getNumber() + 1)
                .pageSize(users.getSize())
                .totalItems(users.getTotalElements())
                .totalPages(users.getTotalPages())
                .build();
        return ApiResponse.<List<UserResponse>>builder()
                .code(200)
                .message("Tìm người dùng thành công")
                .data(response)
                .metaData(metadata)
                .build();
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
        return toResponse(user, true);
    }

    private UserResponse toResponse(User user, boolean resolveAvatar) {
        return UserResponse.builder()
                .id(user.getId())
                .username(user.getUsername())
                .fullName(user.getFullName())
                .role(user.getRole())
                .avatarUrl(resolveAvatar
                        ? avatarStorageService.resolveAvatarUrl(user.getId(), user.getAvatarUrl())
                        : null)
                .accountStatus(user.getAccountStatus())
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .build();
    }
}
