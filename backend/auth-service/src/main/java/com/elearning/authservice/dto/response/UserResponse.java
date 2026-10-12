package com.elearning.authservice.dto.response;

import lombok.Builder;
import lombok.Value;

import java.time.LocalDateTime;

@Value
@Builder
public class UserResponse {
    String id;
    String username;
    String fullName;
    String role;
    String avatarUrl;
    String accountStatus;
    LocalDateTime createdAt;
    LocalDateTime updatedAt;
}
