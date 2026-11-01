package com.elearning.course.kafka.consumer;

import com.elearning.course.kafka.dto.OrderSagaCommand;
import com.elearning.course.kafka.dto.OrderSagaEvent;
import com.elearning.course.entity.Enrollment;
import com.elearning.course.exception.AppException;
import com.elearning.course.repository.CourseRepository;
import com.elearning.course.service.EnrollmentService;
import com.elearning.course.kafka.producer.OrderSagaEventProducer;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.BackOff;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.annotation.RetryableTopic;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class OrderSagaCommandConsumer {
    private final ObjectMapper objectMapper;
    private final EnrollmentService enrollmentService;
    private final CourseRepository courseRepository;
    private final OrderSagaEventProducer eventProducer;

    @RetryableTopic(
            attempts = "4",
            backOff = @BackOff(delay = 1000, multiplier = 2.0, maxDelay = 10000),
            retryTopicSuffix = "-enrollment-retry",
            dltTopicSuffix = "-enrollment-dlt")
    @KafkaListener(
            topics = "${payment.order-saga-command-topic}",
            groupId = "${payment.order-saga-consumer-group:course-service-order-saga}")
    // Cấp quyền học và phát event thành công theo lệnh saga.
    public void onCommand(String payload) {
        try {
            OrderSagaCommand command = objectMapper.readValue(payload, OrderSagaCommand.class);
            if (!"COMMAND_ENROLL_COURSE".equals(command.getEventType())) {
                log.info("Ignoring unsupported saga command {} for order {}",
                        command.getEventType(), command.getOrderId());
                return;
            }
            log.info("Received enrollment command for order {} from Kafka", command.getOrderId());
            Enrollment enrollment;
            try {
                enrollment = enrollmentService.enrollPaidCourse(
                        command.getCourseId(), command.getStudentId(), command.getActivationCode());
            } catch (AppException exception) {
                String failureReason = exception.getMessage();
                if (failureReason == null || failureReason.isBlank()) {
                    failureReason = exception.getClass().getSimpleName();
                }
                eventProducer.publish(command.getOrderId(), OrderSagaEvent.builder()
                        .eventType("EVENT_ENROLL_FAILED")
                        .orderId(command.getOrderId())
                        .studentId(command.getStudentId())
                        .courseId(command.getCourseId())
                        .failureReason(failureReason)
                        .build());
                log.warn("Enrollment business operation failed for order {}; published failure event",
                        command.getOrderId());
                return;
            }
            String courseName = courseRepository.findById(command.getCourseId())
                    .orElseThrow(() -> new IllegalStateException("Course not found"))
                    .getTitle();
            OrderSagaEvent event = new OrderSagaEvent(
                    "EVENT_ENROLL_SUCCESS",
                    command.getOrderId(),
                    command.getStudentId(),
                    command.getCourseId(),
                    courseName,
                    enrollment.getActivationCode(),
                    command.getStudentName(),
                    command.getEmail(),
                    null);
            eventProducer.publish(command.getOrderId(), event);
            log.info("Enrollment completed for order {}; published success event", command.getOrderId());
        } catch (Exception exception) {
            log.error("Failed to process enrollment command from Kafka", exception);
            throw new IllegalStateException("Failed to process course enrollment command", exception);
        }
    }
}
