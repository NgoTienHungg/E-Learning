package com.elearning.paymentservice.kafka.producer;

import com.elearning.paymentservice.entity.OutboxTable;
import com.elearning.paymentservice.repository.OutboxTableRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;


import java.util.List;
import java.util.concurrent.TimeUnit;

@Component
@RequiredArgsConstructor
@Slf4j
public class OutboxPoller {
    private final OutboxTableRepository outboxRepository;
    private final KafkaTemplate<String, String> kafkaTemplate;

    @Value("${payment.order-saga-command-topic}")
    private String commandTopic;

    @Scheduled(fixedDelayString = "${payment.outbox.poll-interval-ms}")
    @Transactional(rollbackFor = Exception.class)
    // Chỉ đánh dấu SENT sau khi Kafka xác nhận đã nhận message.
    public void publishPendingCommands() {
        List<OutboxTable> pending = outboxRepository.findPendingForUpdate("PENDING", PageRequest.of(0, 100));
        if (!pending.isEmpty()) {
            log.info("Found {} pending saga outbox command(s)", pending.size());
        }

        for (OutboxTable entry : pending) {
            try {
                log.info("Publishing enrollment command for order {} to topic {}", entry.getAggregateId(), commandTopic);

                // Gửi Kafka và block chờ tối đa 10 giây
                kafkaTemplate.send(commandTopic, entry.getAggregateId(), entry.getPayload()).get(10, TimeUnit.SECONDS);

                entry.setStatus("SENT");
                log.info("Marked saga outbox command {} for order {} as SENT",
                        entry.getId(), entry.getAggregateId());
            } catch (Exception exception) {
                log.error("Failed to publish saga outbox command {} for order {}",
                        entry.getId(), entry.getAggregateId(), exception);
                // Văng exception để kích hoạt @Transactional rollback toàn bộ lô
                throw new IllegalStateException("Failed to publish outbox entry " + entry.getId(), exception);
            }
        }
    }
}
