package com.elearning.paymentservice.controller;

import com.elearning.paymentservice.dto.request.CreateOrderRequest;
import com.elearning.paymentservice.dto.response.CourseRevenueReportResponse;
import com.elearning.paymentservice.dto.response.CreateOrderResponse;
import com.elearning.paymentservice.dto.response.OrderStatusResponse;
import com.elearning.paymentservice.dto.response.OrderHistoryResponse;
import com.elearning.paymentservice.dto.response.TeacherRevenueReportResponse;
import com.elearning.paymentservice.service.PaymentOrderService;
import com.elearning.paymentservice.service.VnpayGatewayService;
import elearning.common.dto.ApiResponse;
import elearning.common.dto.MetaData;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;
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

    // Tạo đơn PENDING và trả URL VNPay để người học thực hiện thanh toán.
    @PostMapping("/orders")
    public ApiResponse<CreateOrderResponse> createOrder(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CreateOrderRequest request,
            HttpServletRequest httpRequest) {
            requirePurchaser(jwt);
            String studentId = userId(jwt);
            return ApiResponse.<CreateOrderResponse>builder()
                    .code(HttpStatus.OK.value())
                    .message("Tạo đơn thanh toán thành công")
                    .data(paymentOrderService.createOrder(
                            request.getCourseId(), studentId, httpRequest.getRemoteAddr()))
                    .build();
    }

    @GetMapping("/orders/{orderId}")
    public ApiResponse<OrderStatusResponse> getOrder(
            @AuthenticationPrincipal Jwt jwt, @PathVariable String orderId) {
        return ApiResponse.<OrderStatusResponse>builder()
                .code(HttpStatus.OK.value())
                .message("Lấy trạng thái đơn hàng thành công")
                .data(paymentOrderService.getOrder(orderId, userId(jwt)))
                .build();
    }

    @GetMapping("/orders/admin")
    public ApiResponse<List<OrderHistoryResponse>> getAdminOrderHistory(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        requireRole(jwt, "ADMIN");
        Page<OrderHistoryResponse> result = paymentOrderService.getAdminOrderHistory(status, search, page, size);
        return ApiResponse.<java.util.List<OrderHistoryResponse>>builder()
                .code(HttpStatus.OK.value())
                .message("Lấy lịch sử đơn hàng thành công")
                .data(result.getContent())
                .metaData(MetaData.builder()
                        .currentPage(result.getNumber() + 1)
                        .pageSize((long) result.getSize())
                        .totalItems(result.getTotalElements())
                        .totalPages(result.getTotalPages())
                        .build())
                .build();
    }

    @PostMapping("/orders/admin/{orderId}/retry-enrollment")
    public ApiResponse<String> retryPaidOrderEnrollment(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String orderId) {
        requireRole(jwt, "ADMIN");
        boolean granted;
        try {
            granted = paymentOrderService.grantAccessForPaidOrder(orderId);
        } catch (RuntimeException exception) {
            boolean failureRecorded = false;
            try {
                int retryCount = paymentOrderService.recordEnrollmentFailure(orderId, exception);
                if (retryCount == 0) {
                    log.error("Manual enrollment retry failure was not recorded for order {}", orderId, exception);
                } else {
                    failureRecorded = true;
                }
            } catch (RuntimeException recordingException) {
                log.error("Failed to record manual enrollment retry failure for order {}", orderId,
                        recordingException);
                log.error("Manual course access grant also failed for order {}", orderId, exception);
            }
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    failureRecorded
                            ? "Không thể cấp khóa học. Hệ thống đã ghi nhận lỗi để tự động thử lại."
                            : "Không thể cấp khóa học hoặc ghi nhận lỗi. Vui lòng kiểm tra lại đơn hàng.",
                    exception);
        }

        if (!granted) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Đơn hàng không còn ở trạng thái chờ cấp khóa học.");
        }
        return ApiResponse.<String>builder()
                .code(HttpStatus.OK.value())
                .message("Cấp khóa học cho đơn hàng thành công")
                .data("ENROLLED")
                .build();
    }

    @GetMapping("/reports/admin/teachers")
    public ApiResponse<TeacherRevenueReportResponse> getAdminTeacherRevenue(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam LocalDate from,
            @RequestParam LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        requireRole(jwt, "ADMIN");
        return ApiResponse.<TeacherRevenueReportResponse>builder()
                .code(HttpStatus.OK.value())
                .message("Lấy báo cáo doanh thu giảng viên thành công")
                .data(paymentOrderService.getAdminTeacherRevenue(from, to, page, size))
                .build();
    }

    @GetMapping("/reports/admin/teachers/{teacherId}/courses")
    public ApiResponse<CourseRevenueReportResponse> getAdminTeacherCourseRevenue(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String teacherId,
            @RequestParam LocalDate from,
            @RequestParam LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        requireRole(jwt, "ADMIN");
        return ApiResponse.<CourseRevenueReportResponse>builder()
                .code(HttpStatus.OK.value())
                .message("Lấy báo cáo doanh thu khóa học của giảng viên thành công")
                .data(paymentOrderService.getTeacherCourseRevenue(teacherId, from, to, page, size))
                .build();
    }

    @GetMapping("/reports/teacher/courses")
    public ApiResponse<CourseRevenueReportResponse> getTeacherCourseRevenue(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam LocalDate from,
            @RequestParam LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        requireRole(jwt, "TEACHER");
        return ApiResponse.<CourseRevenueReportResponse>builder()
                .code(HttpStatus.OK.value())
                .message("Lấy báo cáo doanh thu khóa học thành công")
                .data(paymentOrderService.getTeacherCourseRevenue(userId(jwt), from, to, page, size))
                .build();
    }

    // VNPay chuyển trình duyệt về đây; xác minh chữ ký rồi điều hướng người học về frontend.
    @GetMapping("/vnpay/return")
    public ResponseEntity<Void> vnpayReturn(@RequestParam Map<String, String> params) {
        log.info("Received VNPay return callback for order {}", params.get("vnp_TxnRef"));
        PaymentOrderService.CallbackResult result;
        if (!vnpayGatewayService.hasValidSignature(params)) {
            log.warn("Rejected VNPay return callback with invalid signature for order {}",
                    params.get("vnp_TxnRef"));
            result = PaymentOrderService.CallbackResult.INVALID_SIGNATURE;
        } else {
            result = paymentOrderService.processVnpayCallback(params);
        }
        String orderId = params.getOrDefault("vnp_TxnRef", "");
        log.info("Processed VNPay return callback for order {} with result {}", orderId, result);
        URI redirect = UriComponentsBuilder.fromUriString(frontendResultUrl)
                .queryParam("orderId", orderId)
                .queryParam("status", result.name())
                .build()
                .toUri();
        return ResponseEntity.status(HttpStatus.FOUND).location(redirect).build();
    }

    // IPN là kết quả server-to-server dùng để cập nhật đơn; chỉ phản hồi thành công sau khi xử lý hợp lệ.
    @GetMapping("/vnpay/ipn")
    public Map<String, String> vnpayIpn(@RequestParam Map<String, String> params) {
        log.info("Received VNPay IPN callback for order {}", params.get("vnp_TxnRef"));
        if (!vnpayGatewayService.hasValidSignature((params))) {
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

    private Map<String, String> ipnResponse(String code, String message) {
        return Map.of("RspCode", code, "Message", message);
    }

    private String userId(Jwt jwt) {
        if (jwt == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Vui lòng đăng nhập để tiếp tục");
        }
        String userId = jwt.getClaimAsString("userId");
        if (userId == null || userId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Không tìm thấy mã người dùng trong thông tin xác thực");
        }
        return userId;
    }

    private void requireRole(Jwt jwt, String role) {
        if (jwt == null || !("ROLE_" + role).equals(jwt.getClaimAsString("scope"))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Bạn không có quyền thực hiện thao tác này");
        }
    }

    private void requirePurchaser(Jwt jwt) {
        if (jwt == null || !List.of("ROLE_USER", "ROLE_STUDENT").contains(jwt.getClaimAsString("scope"))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Chỉ học viên mới được phép mua khóa học");
        }
    }
}
