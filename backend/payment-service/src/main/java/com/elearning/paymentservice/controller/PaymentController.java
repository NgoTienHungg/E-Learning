package com.elearning.paymentservice.controller;

import com.elearning.paymentservice.dto.request.CreateOrderRequest;
import com.elearning.paymentservice.dto.response.CreateOrderResponse;
import com.elearning.paymentservice.dto.response.OrderStatusResponse;
import com.elearning.paymentservice.service.PaymentOrderService;
import com.elearning.paymentservice.service.VnpayGatewayService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/payments")
@RequiredArgsConstructor
@Slf4j
public class PaymentController {
    private final PaymentOrderService paymentOrderService;
    private final VnpayGatewayService vnpayGatewayService;

    @Value("${payment.frontend-result-url}")
    private String frontendResultUrl;

    @PostMapping("/orders")
    public CreateOrderResponse createOrder(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateOrderRequest request,
            HttpServletRequest httpRequest) {
        String studentId = userId(jwt);
        String email = jwt.getClaimAsString("email");
        if (email == null || email.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "The authenticated user token must include an email claim");
        }
        String name = jwt.getClaimAsString("name");
        if (name == null || name.isBlank()) {
            name = jwt.getClaimAsString("fullName");
        }
        if (name == null || name.isBlank()) {
            name = email;
        }
        return paymentOrderService.createOrder(
                request.getCourseId(), studentId, name, email, httpRequest.getRemoteAddr());
    }

    @GetMapping("/orders/{orderId}")
    public OrderStatusResponse getOrder(@AuthenticationPrincipal Jwt jwt, @PathVariable String orderId) {
        return paymentOrderService.getOrder(orderId, userId(jwt));
    }

    @GetMapping("/vnpay/return")
    public ResponseEntity<Void> vnpayReturn(@RequestParam Map<String, String> params) {
        log.info("Received VNPay return callback for order {}", params.get("vnp_TxnRef"));
        PaymentOrderService.CallbackResult result = handleCallback(params);
        String orderId = params.getOrDefault("vnp_TxnRef", "");
        log.info("Processed VNPay return callback for order {} with result {}", orderId, result);
        URI redirect = UriComponentsBuilder.fromUriString(frontendResultUrl)
                .queryParam("orderId", orderId)
                .queryParam("status", result.name())
                .build()
                .toUri();
        return ResponseEntity.status(HttpStatus.FOUND).location(redirect).build();
    }

    @GetMapping("/vnpay/ipn")
    public Map<String, String> vnpayIpn(@RequestParam Map<String, String> params) {
        log.info("Received VNPay IPN callback for order {}", params.get("vnp_TxnRef"));
        if (!vnpayGatewayService.hasValidSignature(params)) {
            log.warn("Rejected VNPay IPN callback with invalid signature for order {}", params.get("vnp_TxnRef"));
            return ipnResponse("97", "Invalid signature");
        }
        PaymentOrderService.CallbackResult result = paymentOrderService.processVnpayCallback(params);
        log.info("Processed VNPay IPN callback for order {} with result {}", params.get("vnp_TxnRef"), result);
        return switch (result) {
            case SUCCESS -> ipnResponse("00", "Confirm Success");
            case ALREADY_PROCESSED -> ipnResponse("02", "Order already confirmed");
            case INVALID_AMOUNT -> ipnResponse("04", "Invalid amount");
            case ORDER_NOT_FOUND -> ipnResponse("01", "Order not found");
            case ORDER_NOT_PENDING -> ipnResponse("02", "Order already confirmed");
            case INVALID_SIGNATURE -> ipnResponse("97", "Invalid signature");
            case PAYMENT_FAILED -> ipnResponse("00", "Confirm Success");
        };
    }

    private PaymentOrderService.CallbackResult handleCallback(Map<String, String> params) {
        if (!vnpayGatewayService.hasValidSignature(params)) {
            log.warn("Rejected VNPay return callback with invalid signature for order {}",
                    params.get("vnp_TxnRef"));
            return PaymentOrderService.CallbackResult.INVALID_SIGNATURE;
        }
        return paymentOrderService.processVnpayCallback(params);
    }

    private Map<String, String> ipnResponse(String code, String message) {
        return Map.of("RspCode", code, "Message", message);
    }

    private String userId(Jwt jwt) {
        if (jwt == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication is required");
        }
        String userId = jwt.getClaimAsString("userId");
        if (userId == null || userId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user id is missing");
        }
        return userId;
    }
}
