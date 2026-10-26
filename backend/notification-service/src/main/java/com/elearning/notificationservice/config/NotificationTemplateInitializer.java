package com.elearning.notificationservice.config;

import com.elearning.notificationservice.entity.NotificationTemplate;
import com.elearning.notificationservice.repository.NotificationTemplateRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@RequiredArgsConstructor
public class NotificationTemplateInitializer {
    private final NotificationTemplateRepository templateRepository;

    @Bean
    ApplicationRunner initializeEnrollmentTemplate(
            @Value("${notification.enroll-template-code}") String templateCode) {
        return args -> {
            if (!templateRepository.existsByTemplateCode(templateCode)) {
                templateRepository.save(NotificationTemplate.builder()
                        .templateCode(templateCode)
                        .subjectTemplate("Đăng ký khóa học {{courseName}} thành công")
                        .bodyTemplate("""
                                <p>Xin chào {{studentName}},</p>
                                <p>Bạn đã đăng ký thành công khóa học <strong>{{courseName}}</strong>.</p>
                                <p>Mã kích hoạt khóa học của bạn: <strong>{{activationCode}}</strong></p>
                                """)
                        .build());
            }
        };
    }
}
