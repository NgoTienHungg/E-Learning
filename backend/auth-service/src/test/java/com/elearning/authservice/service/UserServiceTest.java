package com.elearning.authservice.service;

import com.elearning.authservice.dto.request.UpdateProfileRequest;
import com.elearning.authservice.entity.User;
import com.elearning.authservice.exception.AppException;
import com.elearning.authservice.repository.UserRepository;
import elearning.common.dto.ApiResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserServiceTest {
    private UserRepository userRepository;
    private MinioAvatarStorageService avatarStorageService;
    private PasswordEncoder passwordEncoder;
    private UserService userService;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        avatarStorageService = mock(MinioAvatarStorageService.class);
        passwordEncoder = mock(PasswordEncoder.class);
        userService = new UserService(userRepository, avatarStorageService, passwordEncoder);
    }

    @Test
    void adminUserListIsPagedAndDoesNotExposePassword() {
        User user = user();
        when(userRepository.findAll(any(PageRequest.class)))
                .thenReturn(new PageImpl<>(List.of(user), PageRequest.of(0, 10), 21));

        ApiResponse<List<com.elearning.authservice.dto.response.UserResponse>> response =
                userService.getAllUsers(0, 10);

        assertEquals(1, response.getData().size());
        assertEquals("user@example.com", response.getData().getFirst().getUsername());
        assertFalse(response.getData().getFirst().toString().contains("secret-password"));
        assertEquals(3, response.getMetadata().getTotalPages());
        assertEquals(21, response.getMetadata().getTotalItems());
    }

    @Test
    void profileUpdateChangesOnlyTheUsersOwnDisplayName() {
        User user = user();
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);
        UpdateProfileRequest request = new UpdateProfileRequest();
        request.setFullName("  Updated Name  ");

        var response = userService.updateMyProfile(user.getId(), request);

        assertEquals("Updated Name", response.getFullName());
        assertEquals("user@example.com", user.getUsername());
        assertEquals("USER", user.getRole());
        assertEquals("secret-password", user.getPassword());
    }

    @Test
    void invalidPaginationIsRejectedBeforeQueryingRepository() {
        assertThrows(AppException.class, () -> userService.getAllUsers(-1, 10));
        verify(userRepository, never()).findAll(any(PageRequest.class));
    }

    private User user() {
        return User.builder()
                .id("6c0b05b1-6b7d-4e6f-9d98-5b5938b52143")
                .username("user@example.com")
                .password("secret-password")
                .fullName("Existing Name")
                .role("USER")
                .accountStatus("ACTIVE")
                .build();
    }
}
