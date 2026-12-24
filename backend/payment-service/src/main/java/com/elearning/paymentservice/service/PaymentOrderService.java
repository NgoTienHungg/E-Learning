package com.elearning.paymentservice.service;

import com.elearning.paymentservice.client.PaidEnrollmentClient;
import com.elearning.paymentservice.client.UserProfileClient;
import com.elearning.paymentservice.dto.request.PaidEnrollmentRequest;
import com.elearning.paymentservice.dto.response.CourseRevenueItem;
import com.elearning.paymentservice.dto.response.CourseRevenueReportResponse;
import com.elearning.paymentservice.dto.response.CreateOrderResponse;
import com.elearning.paymentservice.dto.response.CourseDetails;
import com.elearning.paymentservice.dto.response.OrderHistoryResponse;
import com.elearning.paymentservice.dto.response.OrderStatusResponse;
import com.elearning.paymentservice.dto.response.TeacherRevenueItemResponse;
import com.elearning.paymentservice.dto.response.TeacherRevenueReportResponse;
import com.elearning.paymentservice.dto.response.UserProfileResponse;
import com.elearning.paymentservice.mapper.OrderMapper;
import com.elearning.paymentservice.entity.Order;
import com.elearning.paymentservice.entity.OrderStatus;
import com.elearning.paymentservice.entity.Payment;
import com.elearning.paymentservice.repository.CourseRevenueProjection;
import com.elearning.paymentservice.repository.OrderRepository;
import com.elearning.paymentservice.repository.PaymentRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
public class PaymentOrderService {
    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final CourseCatalogService courseCatalogService;
    private final PaidEnrollmentClient paidEnrollmentClient;
    private final UserProfileClient userProfileClient;
    private final VnpayGatewayService vnpayGatewayService;
    private final OrderMapper orderMapper;
    private final ObjectMapper objectMapper;
    private final String internalServiceApiKey;
    @Value("${payment.enrollment-admin-alert-after-attempts:5}")
    private int enrollmentAdminAlertAfterAttempts;
    @Value("${payment.enrollment-retry-base-delay-ms:5000}")
    private long enrollmentRetryBaseDelayMs;
    @Value("${payment.enrollment-retry-max-delay-ms:300000}")
    private long enrollmentRetryMaxDelayMs;

    public PaymentOrderService(
            OrderRepository orderRepository,
            PaymentRepository paymentRepository,
            CourseCatalogService courseCatalogService,
            PaidEnrollmentClient paidEnrollmentClient,
            UserProfileClient userProfileClient,
            VnpayGatewayService vnpayGatewayService,
            OrderMapper orderMapper,
            ObjectMapper objectMapper,
            @Value("${internal.service-api-key:}") String internalServiceApiKey) {
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.courseCatalogService = courseCatalogService;
        this.paidEnrollmentClient = paidEnrollmentClient;
        this.userProfileClient = userProfileClient;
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
        if (studentId.equals(course.getTeacherId())) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN, "Chủ khóa học không cần mua khóa học của chính mình");
        }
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

    @Transactional(readOnly = true)
    public Page<OrderHistoryResponse> getAdminOrderHistory(String status, String search, int page, int size) {
        String normalizedStatus = status == null || status.isBlank() ? null : status.trim().toUpperCase();
        if (normalizedStatus != null
                && !List.of("PENDING", "PAID", "ENROLLED", "CANCELLED").contains(normalizedStatus)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Trạng thái đơn hàng không hợp lệ");
        }
        String normalizedSearch = search == null || search.isBlank() ? null : search.trim();
        List<String> matchingStudentIds = findStudentIdsByName(normalizedSearch);
        List<String> queryStudentIds = matchingStudentIds.isEmpty() ? List.of("") : matchingStudentIds;
        Page<Order> orders = orderRepository.searchOrderHistory(
                normalizedStatus,
                normalizedSearch,
                queryStudentIds,
                !matchingStudentIds.isEmpty(),
                pageRequest(page, size, "createdAt"));
        Map<String, UserProfileResponse> students = new HashMap<>();
        Map<String, CourseDetails> courses = new HashMap<>();
        return orders.map(order -> {
            UserProfileResponse student = students.computeIfAbsent(
                    order.getStudentId(), this::getAdminUser);
            CourseDetails course = courses.computeIfAbsent(
                    order.getCourseId(), courseCatalogService::getCourseDetails);
            return OrderHistoryResponse.builder()
                    .orderId(order.getId())
                    .studentName(displayValue(student.getFullName(), "Học viên"))
                    .studentId(order.getStudentId())
                    .studentEmail(student.getUsername())
                    .courseId(order.getCourseId())
                    .courseTitle(displayValue(course.getTitle(), "Khóa học"))
                    .amount(order.getAmount())
                    .status(order.getStatus())
                    .enrollmentRetryCount(enrollmentRetryCount(order))
                    .enrollmentLastError(order.getEnrollmentLastError())
                    .enrollmentLastAttemptAt(order.getEnrollmentLastAttemptAt())
                    .enrollmentNextRetryAt(order.getEnrollmentNextRetryAt())
                    .enrollmentNeedsAttention(
                            OrderStatus.PAID.name().equals(order.getStatus())
                                    && enrollmentRetryCount(order) >= enrollmentAdminAlertAfterAttempts)
                    .createdAt(order.getCreatedAt())
                    .updatedAt(order.getUpdatedAt())
                    .build();
        });
    }

    @Transactional(readOnly = true)
    public TeacherRevenueReportResponse getAdminTeacherRevenue(LocalDate from, LocalDate to, int page, int size) {
        validateDateRange(from, to);
        LocalDateTime start = from.atStartOfDay();
        LocalDateTime end = to.plusDays(1).atStartOfDay();
        List<CourseSales> sales = findCourseSales(start, end);
        Map<String, TeacherRevenueAccumulator> revenueByTeacher = new HashMap<>();
        sales.stream().filter(sale -> sale.teacherId() != null && !sale.teacherId().isBlank())
                .forEach(sale -> revenueByTeacher.computeIfAbsent(
                        sale.teacherId(), TeacherRevenueAccumulator::new).add(sale));
        List<TeacherRevenueAccumulator> teachers = revenueByTeacher.values().stream()
                .sorted(Comparator.comparingDouble(TeacherRevenueAccumulator::revenue).reversed()
                        .thenComparing(TeacherRevenueAccumulator::teacherId))
                .toList();
        Pageable pageable = reportPageable(page, size);
        Page<TeacherRevenueAccumulator> teacherPage = paginate(teachers, pageable);
        List<TeacherRevenueItemResponse> items = teacherPage.getContent().stream().map(teacher -> {
            UserProfileResponse profile = getAdminUser(teacher.teacherId());
            return TeacherRevenueItemResponse.builder()
                    .teacherId(teacher.teacherId())
                    .teacherName(displayValue(profile.getFullName(), "Giảng viên"))
                    .teacherEmail(profile.getUsername())
                    .revenue(teacher.revenue())
                    .paidOrders(teacher.paidOrders())
                    .build();
        }).toList();
        double totalRevenue = teachers.stream().mapToDouble(TeacherRevenueAccumulator::revenue).sum();
        long paidOrders = teachers.stream().mapToLong(TeacherRevenueAccumulator::paidOrders).sum();
        return TeacherRevenueReportResponse.builder()
                .items(items)
                .totalRevenue(totalRevenue)
                .paidOrders(paidOrders)
                .currentPage(teacherPage.getNumber())
                .pageSize(teacherPage.getSize())
                .totalItems(teacherPage.getTotalElements())
                .totalPages(teacherPage.getTotalPages())
                .build();
    }

    @Transactional(readOnly = true)
    public CourseRevenueReportResponse getTeacherCourseRevenue(
            String teacherId, LocalDate from, LocalDate to, int page, int size) {
        validateDateRange(from, to);
        LocalDateTime start = from.atStartOfDay();
        LocalDateTime end = to.plusDays(1).atStartOfDay();
        List<CourseSales> sales = findCourseSales(start, end).stream()
                .filter(sale -> teacherId.equals(sale.teacherId()))
                .sorted(Comparator.comparingDouble(CourseSales::revenue).reversed()
                        .thenComparing(CourseSales::courseTitle))
                .toList();
        Pageable pageable = reportPageable(page, size);
        Page<CourseSales> coursePage = paginate(sales, pageable);
        List<CourseRevenueItem> items = coursePage.getContent().stream()
                .map(sale -> CourseRevenueItem.builder()
                        .courseId(sale.courseId())
                        .courseTitle(displayValue(sale.courseTitle(), "Khóa học"))
                        .revenue(sale.revenue())
                        .paidOrders(sale.paidOrders())
                        .build())
                .toList();
        return CourseRevenueReportResponse.builder()
                .items(items)
                .totalRevenue(sales.stream().mapToDouble(CourseSales::revenue).sum())
                .paidOrders(sales.stream().mapToLong(CourseSales::paidOrders).sum())
                .currentPage(coursePage.getNumber())
                .pageSize(coursePage.getSize())
                .totalItems(coursePage.getTotalElements())
                .totalPages(coursePage.getTotalPages())
                .build();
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
            throw new IllegalStateException("Chưa cấu hình khóa API dùng cho giao tiếp nội bộ");
        }
        paidEnrollmentClient.enrollPaidCourse(
                internalServiceApiKey, new PaidEnrollmentRequest(order.getCourseId(), order.getStudentId()));
        order.setStatus(OrderStatus.ENROLLED.name());
        order.setEnrollmentLastError(null);
        order.setEnrollmentLastAttemptAt(null);
        order.setEnrollmentNextRetryAt(null);
        orderRepository.save(order);
        log.info("Course access granted for paid order {}", orderId);
        return true;
    }

    @Transactional(rollbackFor = Exception.class)
    public int recordEnrollmentFailure(String orderId, RuntimeException exception) {
        Order order = orderRepository.findByIdForUpdate(orderId).orElse(null);
        if (order == null || !OrderStatus.PAID.name().equals(order.getStatus())) {
            return 0;
        }

        int retryCount = enrollmentRetryCount(order);
        String message = exception.getMessage();
        String error = exception.getClass().getSimpleName()
                + (message == null || message.isBlank() ? "" : ": " + message);
        if (error.length() > 1000) {
            error = error.substring(0, 1000);
        }
        int nextRetryCount = retryCount + 1;
        LocalDateTime attemptedAt = LocalDateTime.now();
        order.setEnrollmentRetryCount(nextRetryCount);
        order.setEnrollmentLastError(error);
        order.setEnrollmentLastAttemptAt(attemptedAt);
        order.setEnrollmentNextRetryAt(attemptedAt.plus(retryDelayMs(nextRetryCount), ChronoUnit.MILLIS));
        orderRepository.save(order);
        return nextRetryCount;
    }

    @Transactional(readOnly = true)
    public OrderStatusResponse getOrder(String orderId, String studentId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy đơn hàng"));
        if (!order.getStudentId().equals(studentId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Đơn hàng không thuộc về người dùng hiện tại");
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

    private int enrollmentRetryCount(Order order) {
        return order.getEnrollmentRetryCount() == null ? 0 : order.getEnrollmentRetryCount();
    }

    private long retryDelayMs(int retryCount) {
        long maxDelay = Math.max(1, enrollmentRetryMaxDelayMs);
        long delay = Math.min(Math.max(1, enrollmentRetryBaseDelayMs), maxDelay);
        for (int attempt = 1; attempt < retryCount && delay < maxDelay; attempt++) {
            delay = delay > maxDelay / 2 ? maxDelay : delay * 2;
        }
        return Math.min(delay, maxDelay);
    }

    private LocalDateTime parsePayDate(String value) {
        if (value == null || value.length() != 14) {
            return null;
        }
        try {
            return LocalDateTime.parse(value, java.time.format.DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
        } catch (java.time.format.DateTimeParseException exception) {
            throw new IllegalArgumentException("Ngày thanh toán VNPay không hợp lệ", exception);
        }
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Không thể chuyển đổi dữ liệu callback VNPay", exception);
        }
    }

    private PageRequest pageRequest(int page, int size, String sort) {
        if (page < 0 || size < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Số trang phải từ 0 và kích thước trang phải lớn hơn 0");
        }
        return PageRequest.of(page, Math.min(size, 100), Sort.by(Sort.Direction.DESC, sort));
    }

    private Pageable reportPageable(int page, int size) {
        if (page < 0 || size < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Số trang phải từ 0 và kích thước trang phải lớn hơn 0");
        }
        return PageRequest.of(page, Math.min(size, 100));
    }

    private <T> Page<T> paginate(List<T> items, Pageable pageable) {
        int start = (int) Math.min(pageable.getOffset(), items.size());
        int end = Math.min(start + pageable.getPageSize(), items.size());
        return new PageImpl<>(items.subList(start, end), pageable, items.size());
    }

    private void validateDateRange(LocalDate from, LocalDate to) {
        if (from == null || to == null || from.isAfter(to)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Khoảng thời gian báo cáo không hợp lệ");
        }
    }

    private List<String> findStudentIdsByName(String search) {
        if (search == null || search.length() < 2) {
            return List.of();
        }
        List<String> studentIds = new ArrayList<>();
        int page = 0;
        int totalPages;
        do {
            var result = userProfileClient.searchAdminUsers(search, page, 100);
            if (result == null || result.getData() == null || result.getMetadata() == null) {
                throw new IllegalStateException("Dịch vụ tìm kiếm người dùng trả về dữ liệu không hợp lệ");
            }
            result.getData().stream()
                    .map(UserProfileResponse::getId)
                    .filter(id -> id != null && !id.isBlank())
                    .forEach(studentIds::add);
            totalPages = result.getMetadata().getTotalPages();
            page++;
        } while (page < totalPages);
        return studentIds;
    }

    private List<CourseSales> findCourseSales(LocalDateTime from, LocalDateTime to) {
        return orderRepository.findCourseSales(from, to).stream()
                .map(sale -> {
                    CourseDetails course = courseCatalogService.getCourseDetails(sale.getCourseId());
                    return new CourseSales(
                            sale.getCourseId(),
                            course.getTitle(),
                            course.getTeacherId(),
                            valueOrZero(sale.getRevenue()),
                            valueOrZero(sale.getPaidOrders()));
                })
                .toList();
    }

    private UserProfileResponse getAdminUser(String userId) {
        return requireProfile(userProfileClient.getAdminUser(userId), "User " + userId);
    }

    private double valueOrZero(Double value) {
        return value == null ? 0 : value;
    }

    private long valueOrZero(Long value) {
        return value == null ? 0 : value;
    }

    private UserProfileResponse requireProfile(
            com.elearning.paymentservice.dto.response.UserProfileApiResponse response, String description) {
        UserProfileResponse profile = response == null ? null : response.getData();
        if (profile == null) {
            throw new IllegalStateException("Không thể tải hồ sơ " + description);
        }
        return profile;
    }

    private String displayValue(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private static final class CourseSales {
        private final String courseId;
        private final String courseTitle;
        private final String teacherId;
        private final double revenue;
        private final long paidOrders;

        private CourseSales(
                String courseId, String courseTitle, String teacherId, double revenue, long paidOrders) {
            this.courseId = courseId;
            this.courseTitle = courseTitle;
            this.teacherId = teacherId;
            this.revenue = revenue;
            this.paidOrders = paidOrders;
        }

        private String courseId() {
            return courseId;
        }

        private String courseTitle() {
            return courseTitle;
        }

        private String teacherId() {
            return teacherId;
        }

        private double revenue() {
            return revenue;
        }

        private long paidOrders() {
            return paidOrders;
        }
    }

    private static final class TeacherRevenueAccumulator {
        private final String teacherId;
        private double revenue;
        private long paidOrders;

        private TeacherRevenueAccumulator(String teacherId) {
            this.teacherId = teacherId;
        }

        private void add(CourseSales sale) {
            revenue += sale.revenue();
            paidOrders += sale.paidOrders();
        }

        private String teacherId() {
            return teacherId;
        }

        private double revenue() {
            return revenue;
        }

        private long paidOrders() {
            return paidOrders;
        }
    }

    public enum CallbackResult {
        SUCCESS, PAYMENT_FAILED, ALREADY_PROCESSED, ORDER_NOT_PENDING, INVALID_AMOUNT, ORDER_NOT_FOUND,
        INVALID_SIGNATURE
    }
}
