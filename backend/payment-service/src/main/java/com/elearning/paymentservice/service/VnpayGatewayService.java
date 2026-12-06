package com.elearning.paymentservice.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.stream.Collectors;

@Service
@Slf4j
public class VnpayGatewayService {
    private static final DateTimeFormatter VNPAY_DATE = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private final String paymentUrl;
    private final String tmnCode;
    private final String hashSecret;
    private final String returnUrl;
    private final String version;
    private final String command;
    private final String orderType;

    public VnpayGatewayService(
            @Value("${vnpay.url}") String paymentUrl,
            @Value("${vnpay.tmn-code}") String tmnCode,
            @Value("${vnpay.hash-secret}") String hashSecret,
            @Value("${vnpay.return-url}") String returnUrl,
            @Value("${vnpay.version}") String version,
            @Value("${vnpay.command}") String command,
            @Value("${vnpay.order-type}") String orderType) {
        this.paymentUrl = paymentUrl;
        this.tmnCode = tmnCode;
        this.hashSecret = hashSecret;
        this.returnUrl = returnUrl;
        this.version = version;
        this.command = command;
        this.orderType = orderType;
    }

    // Tạo URL thanh toán VNPay với tham số đã ký; VNPay dùng URL này để thu tiền từ người học.
    public String createPaymentUrl(
            String orderId, BigDecimal amount, String ipAddress, LocalDateTime transactionCreateDate) {
        if (tmnCode.isBlank() || hashSecret.isBlank()) {
            throw new IllegalStateException("Chưa cấu hình mã TMN và khóa bí mật VNPay");
        }
        SortedMap<String, String> params = new TreeMap<>();
        params.put("vnp_Version", version);
        params.put("vnp_Command", command);
        params.put("vnp_TmnCode", tmnCode);
        params.put("vnp_Amount", amount.multiply(BigDecimal.valueOf(100)).longValueExact() + "");
        params.put("vnp_CurrCode", "VND");
        params.put("vnp_TxnRef", orderId);
        params.put("vnp_OrderInfo", "Thanh toán đơn hàng khóa học " + orderId);
        params.put("vnp_OrderType", orderType);
        params.put("vnp_Locale", "vn");
        params.put("vnp_ReturnUrl", returnUrl);
        params.put("vnp_IpAddr", ipAddress);
        params.put("vnp_CreateDate", transactionCreateDate.format(VNPAY_DATE));
        params.put("vnp_ExpireDate", transactionCreateDate.plusMinutes(15).format(VNPAY_DATE));

        String query = encode(params);
        log.info("Generated VNPay payment URL for order {}", orderId);
        return paymentUrl + "?" + query + "&vnp_SecureHash=" + hmacSha512(query);
    }

    // Kiểm tra chữ ký callback để chỉ xử lý kết quả thanh toán do VNPay gửi và chưa bị sửa đổi.
    public boolean hasValidSignature(Map<String, String> requestParams) {
        if (hashSecret.isBlank()) {
            throw new IllegalStateException("Chưa cấu hình khóa bí mật VNPay");
        }
        SortedMap<String, String> params = new TreeMap<>();
        requestParams.forEach((key, value) -> {
            if (key.startsWith("vnp_") && !key.equals("vnp_SecureHash")
                    && !key.equals("vnp_SecureHashType") && value != null) {
                params.put(key, value);
            }
        });
        String suppliedHash = requestParams.get("vnp_SecureHash");
        if (suppliedHash == null) {
            return false;
        }
        byte[] expected = hmacSha512(encode(params)).getBytes(StandardCharsets.US_ASCII);
        byte[] supplied = suppliedHash.getBytes(StandardCharsets.US_ASCII);
        return MessageDigest.isEqual(expected, supplied);
    }

    private String encode(SortedMap<String, String> params) {
        return params.entrySet().stream()
                .map(entry -> urlEncode(entry.getKey()) + "=" + urlEncode(entry.getValue()))
                .collect(Collectors.joining("&"));
    }

    private String urlEncode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private String hmacSha512(String data) {
        try {
            Mac hmac = Mac.getInstance("HmacSHA512");
            hmac.init(new SecretKeySpec(hashSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA512"));
            byte[] hash = hmac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte value : hash) {
                hex.append(String.format("%02x", value));
            }
            return hex.toString();
        } catch (Exception exception) {
            throw new IllegalStateException("Không thể tạo chữ ký cho yêu cầu VNPay", exception);
        }
    }
}
