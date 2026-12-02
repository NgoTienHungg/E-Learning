package com.elearning.authservice.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UpdateAccountStatusRequest {
    @NotBlank
    @Pattern(regexp = "ACTIVE|LOCKED", message = "Trạng thái tài khoản không hợp lệ")
    private String accountStatus;
}
