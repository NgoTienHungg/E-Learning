package com.elearning.paymentservice.service;

import com.elearning.paymentservice.dto.response.CreateOrderResponse;
import com.elearning.paymentservice.dto.response.CourseDetails;
import com.elearning.paymentservice.dto.response.OrderStatusResponse;
import com.elearning.paymentservice.kafka.dto.OrderSagaEvent;
import com.elearning.paymentservice.kafka.dto.OrderSagaCommand;
import com.elearning.paymentservice.mapper.OrderMapper;
import com.elearning.paymentservice.entity.Order;
import com.elearning.paymentservice.entity.OrderSagaState;
import com.elearning.paymentservice.entity.OutboxTable;
import com.elearning.paymentservice.entity.Payment;
import com.elearning.paymentservice.repository.OrderRepository;
import com.elearning.paymentservice.repository.OrderSagaStateRepository;
import com.elearning.paymentservice.repository.OutboxTableRepository;
import com.elearning.paymentservice.repository.PaymentRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;

@Service
@Slf4j
@AllArgsConstructor
public class PaymentOrderService {
    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final OrderSagaStateRepository sagaRepository;
    private final OutboxTableRepository outboxRepository;
    private final CourseCatalogService courseCatalogService;
    private final VnpayGatewayService vnpayGatewayService;
    private final OrderMapper orderMapper;
    private final ObjectMapper objectMapper;

    @Transactional(rollbackFor = Exception.class)
    public CreateOrderResponse createOrder(String courseId, String studentId, String studentName,
                                          String email, String ipAddress) {
        log.info("Creating payment order for student {} and course {}", studentId, courseId);
        CourseDetails course = courseCatalogService.getPublishedCourse(courseId);
        Order order = orderRepository.save(Order.builder()
                .studentId(studentId)
                .studentName(studentName)
                .studentEmail(email)
                .courseId(course.getId())
                .amount(course.getPrice().doubleValue())
                .status("PENDING")
                .build());
        String paymentUrl = vnpayGatewayService.createPaymentUrl(order.getId(), course.getPrice(), ipAddress);
        log.info("Created payment order {} with status {}", order.getId(), order.getStatus());
        return orderMapper.toCreateOrderResponse(order, paymentUrl);
    }

    @Transactional(rollbackFor = Exception.class)
    // Xác thực và ghi nhận kết quả VNPay trong cùng transaction.
    public CallbackResult processVnpayCallback(Map<String, String> params) {
        String orderId = params.get("vnp_TxnRef");
        if (orderId == null || orderId.isBlank()) {
            log.warn("Received VNPay callback without a transaction reference");
            return CallbackResult.ORDER_NOT_FOUND;
        }
        log.info("Processing VNPay callback for order {}", orderId);
        Order order = orderRepository.findByIdForUpdate(orderId).orElse(null);
        if (order == null) {
            log.warn("VNPay callback references unknown order {}", orderId);
            return CallbackResult.ORDER_NOT_FOUND;
        }
        if ("PAID".equals(order.getStatus())) {
            log.info("Ignoring duplicate successful VNPay callback for order {}", orderId);
            return CallbackResult.ALREADY_PROCESSED;
        }
        if (!"PENDING".equals(order.getStatus())) {
            log.warn("Ignoring VNPay callback for order {} in status {}", orderId, order.getStatus());
            return CallbackResult.ORDER_NOT_PENDING;
        }
        if (!amountMatches(order.getAmount(), params.get("vnp_Amount"))) {
            log.warn("VNPay callback amount does not match order {}", orderId);
            return CallbackResult.INVALID_AMOUNT;
        }

        boolean success = "00".equals(params.get("vnp_ResponseCode"));
        String transactionId = params.get("vnp_TransactionNo");
        if (transactionId != null && paymentRepository
                .existsByPaymentGatewayAndGatewayTransactionId("VNPAY", transactionId)) {
            log.warn("Ignoring duplicate VNPay transaction {} for order {}", transactionId, orderId);
            return CallbackResult.ALREADY_PROCESSED;
        }
        order.setStatus(success ? "PAID" : "CANCELLED");
        paymentRepository.save(Payment.builder()
                .order(order)
                .paymentGateway("VNPAY")
                .gatewayTransactionId(transactionId)
                .gatewayResponseCode(params.get("vnp_ResponseCode"))
                .payDate(parsePayDate(params.get("vnp_PayDate")))
                .status(success ? "SUCCESS" : "FAILED")
                .rawResponseData(toJson(params))
                .build());

        if (success) {
            createSagaAndOutbox(order);
            log.info("VNPay payment succeeded for order {}; enrollment command queued in outbox", orderId);
            return CallbackResult.SUCCESS;
        }
        log.info("VNPay payment failed for order {} with response code {}", orderId,
                params.get("vnp_ResponseCode"));
        return CallbackResult.PAYMENT_FAILED;
    }

    @Transactional(readOnly = true)
    public OrderStatusResponse getOrder(String orderId, String studentId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order was not found"));
        if (!order.getStudentId().equals(studentId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Order does not belong to the current user");
        }
        return orderMapper.toOrderStatusResponse(order);
    }

    @Transactional(rollbackFor = Exception.class)
    public void processSagaEvent(OrderSagaEvent event) {
        if (!"EVENT_ENROLL_SUCCESS".equals(event.getEventType())
                && !"EVENT_ENROLL_FAILED".equals(event.getEventType())) {
            return;
        }
        if (event.getOrderId() == null || event.getOrderId().isBlank()) {
            throw new IllegalArgumentException("Saga event order id is required");
        }

        OrderSagaState saga = sagaRepository.findByIdForUpdate(event.getOrderId())
                .orElseThrow(() -> new IllegalStateException(
                        "Saga state not found for order " + event.getOrderId()));
        if ("COMPLETED".equals(saga.getStatus()) || "REFUND_REQUESTED".equals(saga.getStatus())
                || "REFUND_FAILED".equals(saga.getStatus())) {
            return;
        }
        if (!"PAYMENT_SUCCESS".equals(saga.getStatus())) {
            throw new IllegalStateException("Unexpected saga status " + saga.getStatus()
                    + " for order " + event.getOrderId());
        }

        if ("EVENT_ENROLL_SUCCESS".equals(event.getEventType())) {
            saga.setStatus("COMPLETED");
            log.info("Enrollment saga completed successfully for order {}", event.getOrderId());
            return;
        }

        log.warn("Enrollment failed for order {}; starting refund compensation: {}",
                event.getOrderId(), event.getFailureReason());
        compensateFailedEnrollment(event, saga);
    }

    private void compensateFailedEnrollment(OrderSagaEvent event, OrderSagaState saga) {
        Order order = orderRepository.findByIdForUpdate(event.getOrderId())
                .orElseThrow(() -> new IllegalStateException("Order not found for saga " + event.getOrderId()));
        Payment payment = paymentRepository.findTopByOrder_IdOrderByCreatedAtDesc(event.getOrderId())
                .orElseThrow(() -> new IllegalStateException("Payment not found for order " + event.getOrderId()));
        long amount = BigDecimal.valueOf(order.getAmount())
                .multiply(BigDecimal.valueOf(100))
                .longValueExact();
        String reason = event.getFailureReason();
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Enrollment failure reason is required");
        }

        Map<String, String> refundResponse = vnpayGatewayService.mockRefundApiResponse(
                order.getId(), amount, reason);
        if (!vnpayGatewayService.hasValidRefundResponseSignature(refundResponse)) {
            throw new IllegalStateException("Mock VNPay refund response has an invalid signature");
        }
        payment.setRefundResponseData(toJson(refundResponse));

        if ("00".equals(refundResponse.get("vnp_ResponseCode"))
                && ("05".equals(refundResponse.get("vnp_TransactionStatus"))
                || "06".equals(refundResponse.get("vnp_TransactionStatus")))) {
            payment.setRefundStatus("REFUND_REQUESTED");
            order.setStatus("REFUND_REQUESTED");
            saga.setStatus("REFUND_REQUESTED");
            log.info("Refund request accepted for order {}; bank processing status {}",
                    order.getId(), refundResponse.get("vnp_TransactionStatus"));
        } else {
            payment.setRefundStatus("REFUND_FAILED");
            order.setStatus("REFUND_FAILED");
            saga.setStatus("REFUND_FAILED");
            log.error("VNPay refund rejected for order {}: response code {}, message {}",
                    order.getId(), refundResponse.get("vnp_ResponseCode"), refundResponse.get("vnp_Message"));
        }
    }

    private void createSagaAndOutbox(Order order) {
        String activationCode = "ACT-" + UUID.randomUUID().toString().replace("-", "")
                .substring(0, 12).toUpperCase();
        sagaRepository.save(orderMapper.toSagaState(order));

        OrderSagaCommand command = orderMapper.toSagaCommand(order, activationCode);
        outboxRepository.save(OutboxTable.builder()
                .aggregateType("ORDER_SAGA")
                .aggregateId(order.getId())
                .eventType(command.getEventType())
                .payload(toJson(command))
                .status("PENDING")
                .build());
        log.info("Created enrollment saga and outbox command for order {}", order.getId());
    }

    private boolean amountMatches(Double amount, String gatewayAmount) {
        if (amount == null || gatewayAmount == null) {
            return false;
        }
        try {
            return BigDecimal.valueOf(amount).multiply(BigDecimal.valueOf(100))
                    .longValueExact() == Long.parseLong(gatewayAmount);
        } catch (ArithmeticException | NumberFormatException exception) {
            return false;
        }
    }

    private LocalDateTime parsePayDate(String value) {
        if (value == null || value.length() != 14) {
            return null;
        }
        try {
            return LocalDateTime.parse(value, java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
        } catch (java.time.format.DateTimeParseException exception) {
            throw new IllegalArgumentException("VNPay payment date is invalid", exception);
        }
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize payment event", exception);
        }
    }

    public enum CallbackResult {
        SUCCESS, PAYMENT_FAILED, ALREADY_PROCESSED, ORDER_NOT_PENDING, INVALID_AMOUNT, ORDER_NOT_FOUND,
        INVALID_SIGNATURE
    }
}
