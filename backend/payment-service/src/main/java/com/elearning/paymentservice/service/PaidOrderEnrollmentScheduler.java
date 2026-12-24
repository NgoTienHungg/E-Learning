package com.elearning.paymentservice.service;

import com.elearning.paymentservice.entity.Order;
import com.elearning.paymentservice.entity.OrderStatus;
import com.elearning.paymentservice.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Component
@RequiredArgsConstructor
@Slf4j
public class PaidOrderEnrollmentScheduler {
    private final OrderRepository orderRepository;
    private final PaymentOrderService paymentOrderService;
    @Value("${payment.enrollment-admin-alert-after-attempts:5}")
    private int adminAlertAfterAttempts;
    private String lastProcessedOrderId = "";

    @Scheduled(fixedDelayString = "${payment.enrollment-retry-delay-ms:1000}")
    public void retryPaidOrdersWithoutEnrollment() {
        var orders = orderRepository.findRetryableOrders(
                OrderStatus.PAID.name(), lastProcessedOrderId, LocalDateTime.now(), PageRequest.of(0, 100));
        if (orders.isEmpty()) {
            lastProcessedOrderId = "";
            return;
        }

        for (Order order : orders) {
            lastProcessedOrderId = order.getId();
            try {
                paymentOrderService.grantAccessForPaidOrder(order.getId());
            } catch (RuntimeException exception) {
                try {
                    int retryCount = paymentOrderService.recordEnrollmentFailure(order.getId(), exception);
                    if (retryCount == 0) {
                        log.error("Enrollment failure was not recorded for order {}", order.getId(), exception);
                    } else if (retryCount == adminAlertAfterAttempts) {
                        log.error("Course access for order {} has failed {} times; admin attention is needed "
                                        + "and automatic retries will continue with backoff",
                                order.getId(), retryCount, exception);
                    } else {
                        log.warn("Failed to grant course access for paid order {}; failure count is {}",
                                order.getId(), retryCount, exception);
                    }
                } catch (RuntimeException recordingException) {
                    log.error("Failed to record enrollment failure for paid order {}", order.getId(),
                            recordingException);
                    log.error("Course access grant also failed for paid order {}", order.getId(), exception);
                }
            }
        }
        if (orders.size() < 100) {
            lastProcessedOrderId = "";
        }
    }
}
