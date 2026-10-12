package com.elearning.authservice.controller;

import com.elearning.authservice.dto.request.AuthenticationRequest;
import com.elearning.authservice.dto.request.IntrospectRequest;
import com.elearning.authservice.dto.request.LogoutRequest;
import com.elearning.authservice.dto.request.RefreshRequest;
import com.elearning.authservice.dto.request.SetRoleRequest;
import com.elearning.authservice.dto.response.AuthenticationResponse;
import com.elearning.authservice.dto.response.IntrospectResponse;
import com.elearning.authservice.service.AuthenticationService;
import com.nimbusds.jose.JOSEException;
import elearning.common.dto.ApiResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;

import java.text.ParseException;

@RestController
@RequiredArgsConstructor
@RequestMapping("/auth")
public class AuthenticationController {
    private final AuthenticationService authenticationService;

    @PostMapping("/login")
    public ApiResponse<AuthenticationResponse> authenticate(@RequestBody AuthenticationRequest request) {
        AuthenticationResponse result = authenticationService.authenticate(request);

        return ApiResponse.<AuthenticationResponse>builder()
                .code(200)
                .message("Authenticated successfully")
                .data(result)
                .build();
    }

    @PostMapping("/admin/login")
    public ApiResponse<AuthenticationResponse> authenticateAdmin(@RequestBody AuthenticationRequest request) {
        AuthenticationResponse result = authenticationService.authenticateAdmin(request);
        return ApiResponse.<AuthenticationResponse>builder()
                .code(200)
                .message("Admin authenticated successfully")
                .data(result)
                .build();
    }

    @PostMapping("/set-role")
    public ApiResponse<AuthenticationResponse> setRole(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody SetRoleRequest request) throws ParseException, JOSEException {
        AuthenticationResponse result = authenticationService.setRole(jwt.getTokenValue(), request.getRole());
        return ApiResponse.<AuthenticationResponse>builder()
                .code(200)
                .message("Role saved successfully")
                .data(result)
                .build();
    }

    @PostMapping("/introspect")
    public ApiResponse<IntrospectResponse> introspect(@RequestBody IntrospectRequest request) throws ParseException, JOSEException {
        var result = authenticationService.introspect(request);

        return ApiResponse.<IntrospectResponse>builder()
                .code(200)
                .message("Introspect token successfully")
                .data(result)
                .build();
    }

    @PostMapping("/refresh")
    public ApiResponse<AuthenticationResponse> refreshToken(@RequestBody RefreshRequest request)
            throws ParseException, JOSEException {
        var result = authenticationService.refreshToken(request);

        return ApiResponse.<AuthenticationResponse>builder()
                .code(200)
                .message("Token refreshed successfully")
                .data(result)
                .build();
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(@RequestBody LogoutRequest request) throws ParseException, JOSEException {
        authenticationService.logout(request);

        return ApiResponse.<Void>builder()
                .code(200)
                .message("Logged out successfully")
                .build();
    }
}