package com.elearning.ai_service.config;

import feign.RequestInterceptor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

@Configuration
public class AiClientConfiguration {

    private static final ThreadLocal<String> TOOL_JWT_TOKEN = new ThreadLocal<>();

    public static void setToolJwtToken(String token) {
        if (token != null && !token.isBlank()) {
            TOOL_JWT_TOKEN.set(token);
        }
    }

    public static void clearToolJwtToken() {
        TOOL_JWT_TOKEN.remove();
    }

    @Bean
    public RequestInterceptor forwardJwtToken() {
        return template -> {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication instanceof JwtAuthenticationToken jwtAuthentication) {
                template.header("Authorization", "Bearer " + jwtAuthentication.getToken().getTokenValue());
                return;
            }
            String toolToken = TOOL_JWT_TOKEN.get();
            if (toolToken != null && !toolToken.isBlank()) {
                template.header("Authorization", "Bearer " + toolToken);
            }
        };
    }
}
