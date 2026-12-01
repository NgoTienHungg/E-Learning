package com.elearning.authservice.config;

import com.elearning.authservice.dto.response.AuthenticationResponse;
import com.elearning.authservice.exception.AppException;
import com.elearning.authservice.exception.ErrorCode;
import com.elearning.authservice.service.AuthenticationService;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@Component
@RequiredArgsConstructor
public class GoogleOAuth2SuccessHandler implements AuthenticationSuccessHandler {
    private final AuthenticationService authenticationService;

    @Value("${app.frontend-url}")
    private String frontendUrl;

    @Override
    public void onAuthenticationSuccess(
            HttpServletRequest request,
            HttpServletResponse response,
            Authentication authentication) throws IOException, ServletException {
        if (!(authentication.getPrincipal() instanceof OAuth2User principal)) {
            redirectToLoginWithError(response);
            return;
        }

        String email = principal.getAttribute("email");
        if (email == null || !Boolean.TRUE.equals(principal.getAttribute("email_verified"))) {
            redirectToLoginWithError(response);
            return;
        }

        AuthenticationResponse result;
        try {
            result = authenticationService.authenticateGoogle(
                    email,
                    principal.getAttribute("name"),
                    principal.getAttribute("picture"));
        } catch (AppException exception) {
            if (exception.getErrorCode() == ErrorCode.ACCOUNT_LOCKED) {
                redirectToLoginWithError(response, "locked");
                return;
            }
            redirectToLoginWithError(response);
            return;
        }

        String token = URLEncoder.encode(result.getToken(), StandardCharsets.UTF_8);
        response.sendRedirect(frontendUrl + "/auth/callback#token=" + token
                + "&requiresRole=" + result.isRequiresRole());
    }

    private void redirectToLoginWithError(HttpServletResponse response) throws IOException {
        redirectToLoginWithError(response, "google");
    }

    private void redirectToLoginWithError(HttpServletResponse response, String error) throws IOException {
        response.sendRedirect(frontendUrl + "/login?error=" + error);
    }
}
