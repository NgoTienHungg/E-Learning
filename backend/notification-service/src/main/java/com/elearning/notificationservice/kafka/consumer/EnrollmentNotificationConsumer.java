package com.elearning.notificationservice.kafka.consumer;

import com.elearning.notificationservice.kafka.dto.OrderSagaEvent;
import com.elearning.notificationservice.entity.Notification;
import com.elearning.notificationservice.entity.NotificationTemplate;
import com.elearning.notificationservice.mapper.NotificationMapper;
import com.elearning.notificationservice.repository.NotificationRepository;
import com.elearning.notificationservice.repository.NotificationTemplateRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.BackOff;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.HtmlUtils;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Map;

@Component
@RequiredArgsConstructor
@Slf4j
public class EnrollmentNotificationConsumer {
    private final ObjectMapper objectMapper;
    private final NotificationMapper notificationMapper;
    private final NotificationRepository notificationRepository;
    private final NotificationTemplateRepository templateRepository;
    private final JavaMailSender mailSender;

    @Value("${notification.enroll-template-code}")
    private String templateCode;

    @Value("${notification.sender}")
    private String sender;

    @RetryableTopic(
            attempts = "${notification.mail-max-attempts:3}",
            backOff = @BackOff(delay = 1000, multiplier = 2.0, maxDelay = 10000),
            retryTopicSuffix = "-notification-retry",
            dltTopicSuffix = "-notification-dlt")
    @KafkaListener(topics = "${notification.order-saga-event-topic}", groupId = "notification-service")
    @Transactional(rollbackFor = Exception.class)
    // Render template, gửi mail và lưu kết quả xử lý event.
    public void onEnrollmentEvent(String payload) {
        try {
            OrderSagaEvent event = objectMapper.readValue(payload, OrderSagaEvent.class);
            if (!"EVENT_ENROLL_SUCCESS".equals(event.getEventType())) {
                log.info("Ignoring non-enrollment-success event {} for order {}",
                        event.getEventType(), event.getOrderId());
                return;
            }
            log.info("Received enrollment success event for order {} from Kafka", event.getOrderId());
            if (event.getOrderId() == null || event.getOrderId().isBlank()
                    || event.getStudentId() == null || event.getStudentId().isBlank()) {
                throw new IllegalArgumentException("Enrollment event is missing its order or student id");
            }
            if (notificationRepository.existsBySourceEventId(event.getOrderId())) {
                log.info("Skipping duplicate enrollment email event for order {}", event.getOrderId());
                return;
            }
            NotificationTemplate template = templateRepository.findByTemplateCode(templateCode)
                    .orElseThrow(() -> new IllegalStateException("Notification template not found: " + templateCode));
            Map<String, String> values = Map.of(
                    "studentName", safeValue(event.getStudentName()),
                    "courseName", safeValue(event.getCourseName()),
                    "activationCode", safeValue(event.getActivationCode()));
            String title = render(template.getSubjectTemplate(), values);
            Map<String, String> htmlValues = Map.of(
                    "studentName", HtmlUtils.htmlEscape(values.get("studentName")),
                    "courseName", HtmlUtils.htmlEscape(values.get("courseName")),
                    "activationCode", HtmlUtils.htmlEscape(values.get("activationCode")));
            String content = render(template.getBodyTemplate(), htmlValues);
            Notification notification = notificationMapper.toPendingEnrollmentNotification(event, title, content);
            try {
                log.info("Sending enrollment activation email for order {}", event.getOrderId());
                sendEmail(event.getEmail(), title, content);
                log.info("Sent enrollment activation email for order {}", event.getOrderId());
            } catch (MessagingException | MailException | IllegalArgumentException exception) {
                log.error("Failed to send enrollment activation email for order {}", event.getOrderId(), exception);
                throw new IllegalStateException(
                        "Failed to send enrollment email for order " + event.getOrderId(), exception);
            }
            notification.setStatus("SENT");
            notification.setSentAt(LocalDateTime.now());
            notificationRepository.save(notification);
            log.info("Saved SENT notification for order {}", event.getOrderId());
        } catch (Exception exception) {
            log.error("Failed to process enrollment notification from Kafka", exception);
            throw new IllegalStateException(
                    "Failed to process enrollment notification: " + exception.getMessage(), exception);
        }
    }

    private void sendEmail(String recipient, String subject, String content) throws MessagingException {
        if (recipient == null || recipient.isBlank()) {
            throw new IllegalArgumentException("Notification recipient email is missing");
        }
        MimeMessage message = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(message, StandardCharsets.UTF_8.name());
        helper.setFrom(sender);
        helper.setTo(recipient);
        helper.setSubject(subject);
        helper.setText(content, true);
        mailSender.send(message);
    }

    private String render(String template, Map<String, String> values) {
        String rendered = template;
        for (Map.Entry<String, String> entry : values.entrySet()) {
            rendered = rendered.replace("{{" + entry.getKey() + "}}", entry.getValue());
        }
        return rendered;
    }

    private String safeValue(String value) {
        return value == null ? "" : value;
    }
}
