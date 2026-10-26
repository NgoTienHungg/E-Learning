package com.elearning.paymentservice.kafka.consumer;

import com.elearning.paymentservice.kafka.dto.OrderSagaEvent;
import com.elearning.paymentservice.service.PaymentOrderService;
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
public class OrderSagaEventConsumer {
    private final ObjectMapper objectMapper;
    private final PaymentOrderService paymentOrderService;

    @RetryableTopic(
            attempts = "4",
            backOff = @BackOff(delay = 1000, multiplier = 2.0, maxDelay = 10000),
            retryTopicSuffix = "-payment-retry",
            dltTopicSuffix = "-payment-dlt")
    @KafkaListener(topics = "${payment.order-saga-event-topic}", groupId = "payment-service-saga")
    public void onSagaEvent(String payload) {
        try {
            OrderSagaEvent event = objectMapper.readValue(payload, OrderSagaEvent.class);
            log.info("Received saga event {} for order {} from Kafka",
                    event.getEventType(), event.getOrderId());
            paymentOrderService.processSagaEvent(event);
        } catch (Exception exception) {
            log.error("Failed to process payment saga event from Kafka", exception);
            throw new IllegalStateException("Failed to process order saga event", exception);
        }
    }
}
