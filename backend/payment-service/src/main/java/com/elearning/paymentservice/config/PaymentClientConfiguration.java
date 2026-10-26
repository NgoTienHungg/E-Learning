package com.elearning.paymentservice.config;

import org.springframework.context.annotation.Configuration;
import feign.RequestInterceptor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

@Configuration
public class PaymentClientConfiguration {
    @org.springframework.context.annotation.Bean
    RequestInterceptor forwardJwtToken() {
        return template -> {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication instanceof JwtAuthenticationToken jwtAuthentication) {
                template.header("Authorization", "Bearer " + jwtAuthentication.getToken().getTokenValue());
            }
        };
    }
}
