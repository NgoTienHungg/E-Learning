package com.elearning.paymentservice.service;

import com.elearning.paymentservice.entity.Order;
import com.elearning.paymentservice.entity.OrderStatus;
import com.elearning.paymentservice.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class PaidOrderEnrollmentScheduler {
    private final OrderRepository orderRepository;
    private final PaymentOrderService paymentOrderService;
    private String lastProcessedOrderId = "";

    @Scheduled(fixedDelayString = "${payment.enrollment-retry-delay-ms:1000}")
    public void retryPaidOrdersWithoutEnrollment() {
        var orders = orderRepository.findTop100ByStatusAndIdGreaterThanOrderByIdAsc(
                OrderStatus.PAID.name(), lastProcessedOrderId);
        if (orders.isEmpty()) {
            lastProcessedOrderId = "";
            return;
        }

        for (Order order : orders) {
            lastProcessedOrderId = order.getId();
            try {
                paymentOrderService.grantAccessForPaidOrder(order.getId());
            } catch (RuntimeException exception) {
                log.error("Failed to grant course access for paid order {}; it will be retried",
                        order.getId(), exception);
            }
        }
        if (orders.size() < 100) {
            lastProcessedOrderId = "";
        }
    }
}
