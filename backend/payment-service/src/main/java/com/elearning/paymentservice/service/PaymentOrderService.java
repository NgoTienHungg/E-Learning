package com.elearning.paymentservice.service;

import com.elearning.paymentservice.client.PaidEnrollmentClient;
import com.elearning.paymentservice.dto.request.PaidEnrollmentRequest;
import com.elearning.paymentservice.dto.response.CreateOrderResponse;
import com.elearning.paymentservice.dto.response.CourseDetails;
import com.elearning.paymentservice.dto.response.OrderStatusResponse;
import com.elearning.paymentservice.mapper.OrderMapper;
import com.elearning.paymentservice.entity.Order;
import com.elearning.paymentservice.entity.OrderStatus;
import com.elearning.paymentservice.entity.Payment;
import com.elearning.paymentservice.repository.OrderRepository;
import com.elearning.paymentservice.repository.PaymentRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Map;

@Service
@Slf4j
public class PaymentOrderService {
    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final CourseCatalogService courseCatalogService;
    private final PaidEnrollmentClient paidEnrollmentClient;
    private final VnpayGatewayService vnpayGatewayService;
    private final OrderMapper orderMapper;
    private final ObjectMapper objectMapper;
    private final String internalServiceApiKey;

    public PaymentOrderService(
            OrderRepository orderRepository,
            PaymentRepository paymentRepository,
            CourseCatalogService courseCatalogService,
            PaidEnrollmentClient paidEnrollmentClient,
            VnpayGatewayService vnpayGatewayService,
            OrderMapper orderMapper,
            ObjectMapper objectMapper,
            @Value("${internal.service-api-key:}") String internalServiceApiKey) {
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.courseCatalogService = courseCatalogService;
        this.paidEnrollmentClient = paidEnrollmentClient;
        this.vnpayGatewayService = vnpayGatewayService;
        this.orderMapper = orderMapper;
        this.objectMapper = objectMapper;
        this.internalServiceApiKey = internalServiceApiKey;
    }

    // Tạo đơn PENDING và sinh URL đã ký để chuyển người học sang VNPay.
    @Transactional(rollbackFor = Exception.class)
    public CreateOrderResponse createOrder(String courseId, String studentId, String ipAddress) {
        log.info("Creating payment order for student {} and course {}", studentId, courseId);
        CourseDetails course = courseCatalogService.getPublishedCourse(courseId);
        LocalDateTime vnpayTransactionDate = LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh"))
                .withNano(0);
        Order order = orderRepository.save(Order.builder()
                .studentId(studentId)
                .courseId(course.getId())
                .amount(course.getPrice().doubleValue())
                .status(OrderStatus.PENDING.name())
                .build());
        String paymentUrl = vnpayGatewayService.createPaymentUrl(
                order.getId(), course.getPrice(), ipAddress, vnpayTransactionDate);
        log.info("Created payment order {} with status {}", order.getId(), order.getStatus());
        return orderMapper.toCreateOrderResponse(order, paymentUrl);
    }

    // Chỉ ghi nhận kết quả thanh toán tại callback; scheduler sẽ cấp quyền sau.
    @Transactional(rollbackFor = Exception.class)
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
        if (OrderStatus.PAID.name().equals(order.getStatus())
                || OrderStatus.ENROLLED.name().equals(order.getStatus())) {
            log.info("Ignoring duplicate successful VNPay callback for order {}", orderId);
            return CallbackResult.ALREADY_PROCESSED;
        }
        if (!OrderStatus.PENDING.name().equals(order.getStatus())) {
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
        order.setStatus(success ? OrderStatus.PAID.name() : OrderStatus.CANCELLED.name());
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
            log.info("VNPay payment succeeded for order {}; course access is pending", orderId);
            return CallbackResult.SUCCESS;
        }
        log.info("VNPay payment failed for order {} with response code {}", orderId,
                params.get("vnp_ResponseCode"));
        return CallbackResult.PAYMENT_FAILED;
    }

    @Transactional(rollbackFor = Exception.class)
    public boolean grantAccessForPaidOrder(String orderId) {
        Order order = orderRepository.findByIdForUpdate(orderId).orElse(null);
        if (order == null || !OrderStatus.PAID.name().equals(order.getStatus())) {
            return false;
        }

        if (internalServiceApiKey.isBlank()) {
            throw new IllegalStateException("Internal service API key is not configured");
        }
        paidEnrollmentClient.enrollPaidCourse(
                internalServiceApiKey, new PaidEnrollmentRequest(order.getCourseId(), order.getStudentId()));
        order.setStatus(OrderStatus.ENROLLED.name());
        orderRepository.save(order);
        log.info("Course access granted for paid order {}", orderId);
        return true;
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
            throw new IllegalStateException("Unable to serialize VNPay callback", exception);
        }
    }

    public enum CallbackResult {
        SUCCESS, PAYMENT_FAILED, ALREADY_PROCESSED, ORDER_NOT_PENDING, INVALID_AMOUNT, ORDER_NOT_FOUND,
        INVALID_SIGNATURE
    }
}
