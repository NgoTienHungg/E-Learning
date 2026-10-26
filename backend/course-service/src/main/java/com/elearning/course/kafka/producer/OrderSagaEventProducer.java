package com.elearning.course.kafka.producer;

import com.elearning.course.kafka.dto.OrderSagaEvent;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Component
@RequiredArgsConstructor
@Slf4j
public class OrderSagaEventProducer {
    private final KafkaTemplate<String, String> kafkaTemplate;
    private final ObjectMapper objectMapper;

    @Value("${payment.order-saga-event-topic}")
    private String eventTopic;

    public void publish(String orderId, OrderSagaEvent event) {
        try {
            String payload = objectMapper.writeValueAsString(event);
            log.info("Publishing saga event {} for order {} to topic {}",
                    event.getEventType(), orderId, eventTopic);
            kafkaTemplate.send(eventTopic, orderId, payload).get(10, TimeUnit.SECONDS);
            log.info("Published saga event {} for order {} to topic {}",
                    event.getEventType(), orderId, eventTopic);
        } catch (JsonProcessingException exception) {
            log.error("Failed to serialize saga event for order {}", orderId, exception);
            throw new IllegalStateException("Failed to serialize enrollment event for order " + orderId, exception);
        } catch (Exception exception) {
            log.error("Failed to publish saga event for order {} to topic {}", orderId, eventTopic, exception);
            throw new IllegalStateException("Failed to publish enrollment event for order " + orderId, exception);
        }
    }
}
