package com.elearning.paymentservice.service;

import org.springframework.beans.factory.annotation.Value;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.UUID;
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

    public String createPaymentUrl(String orderId, BigDecimal amount, String ipAddress) {
        if (tmnCode.isBlank() || hashSecret.isBlank()) {
            throw new IllegalStateException("VNPay TMN code and hash secret must be configured");
        }
        LocalDateTime now = LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        SortedMap<String, String> params = new TreeMap<>();
        params.put("vnp_Version", version);
        params.put("vnp_Command", command);
        params.put("vnp_TmnCode", tmnCode);
        params.put("vnp_Amount", amount.multiply(BigDecimal.valueOf(100)).longValueExact() + "");
        params.put("vnp_CurrCode", "VND");
        params.put("vnp_TxnRef", orderId);
        params.put("vnp_OrderInfo", "Payment for course order " + orderId);
        params.put("vnp_OrderType", orderType);
        params.put("vnp_Locale", "vn");
        params.put("vnp_ReturnUrl", returnUrl);
        params.put("vnp_IpAddr", ipAddress);
        params.put("vnp_CreateDate", now.format(VNPAY_DATE));
        params.put("vnp_ExpireDate", now.plusMinutes(15).format(VNPAY_DATE));

        String query = encode(params);
        log.info("Generated VNPay payment URL for order {}", orderId);
        return paymentUrl + "?" + query + "&vnp_SecureHash=" + hmacSha512(query);
    }

    public boolean hasValidSignature(Map<String, String> requestParams) {
        if (hashSecret.isBlank()) {
            throw new IllegalStateException("VNPay hash secret must be configured");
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

    public Map<String, String> mockRefundApiResponse(String orderId, long amount, String failureReason) {
        if (tmnCode.isBlank() || hashSecret.isBlank()) {
            throw new IllegalStateException("VNPay TMN code and hash secret must be configured");
        }
        if (orderId == null || orderId.isBlank() || amount <= 0
                || failureReason == null || failureReason.isBlank()) {
            throw new IllegalArgumentException("Order id, positive amount, and failure reason are required");
        }

        LocalDateTime now = LocalDateTime.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        Map<String, String> response = new LinkedHashMap<>();
        response.put("vnp_ResponseId", UUID.randomUUID().toString().replace("-", ""));
        response.put("vnp_Command", "refund");
        response.put("vnp_TmnCode", tmnCode);
        response.put("vnp_TxnRef", orderId);
        response.put("vnp_Amount", Long.toString(amount));
        String orderInfo = "Mock full refund for order " + orderId + ": " + failureReason;
        response.put("vnp_OrderInfo", orderInfo.substring(0, Math.min(orderInfo.length(), 255)));
        response.put("vnp_ResponseCode", "00");
        response.put("vnp_Message", "Refund request accepted by mock VNPay sandbox");
        response.put("vnp_BankCode", "MOCK");
        response.put("vnp_PayDate", now.format(VNPAY_DATE));
        response.put("vnp_TransactionNo", Long.toString(System.currentTimeMillis()));
        response.put("vnp_TransactionType", "02");
        response.put("vnp_TransactionStatus", "06");
        response.put("vnp_SecureHash", hmacSha512(refundResponseHashData(response)));
        log.info("Generated mock VNPay refund response for order {}", orderId);
        return response;
    }

    public boolean hasValidRefundResponseSignature(Map<String, String> response) {
        String suppliedHash = response.get("vnp_SecureHash");
        if (suppliedHash == null || hashSecret.isBlank()) {
            return false;
        }
        for (String key : new String[] {
                "vnp_ResponseId", "vnp_Command", "vnp_ResponseCode", "vnp_Message", "vnp_TmnCode",
                "vnp_TxnRef", "vnp_Amount", "vnp_BankCode", "vnp_PayDate", "vnp_TransactionNo",
                "vnp_TransactionType", "vnp_TransactionStatus", "vnp_OrderInfo"
        }) {
            if (response.get(key) == null) {
                return false;
            }
        }
        byte[] expected = hmacSha512(refundResponseHashData(response)).getBytes(StandardCharsets.US_ASCII);
        byte[] supplied = suppliedHash.getBytes(StandardCharsets.US_ASCII);
        return MessageDigest.isEqual(expected, supplied);
    }

    private String refundResponseHashData(Map<String, String> response) {
        return String.join("|",
                response.get("vnp_ResponseId"),
                response.get("vnp_Command"),
                response.get("vnp_ResponseCode"),
                response.get("vnp_Message"),
                response.get("vnp_TmnCode"),
                response.get("vnp_TxnRef"),
                response.get("vnp_Amount"),
                response.get("vnp_BankCode"),
                response.get("vnp_PayDate"),
                response.get("vnp_TransactionNo"),
                response.get("vnp_TransactionType"),
                response.get("vnp_TransactionStatus"),
                response.get("vnp_OrderInfo"));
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
            throw new IllegalStateException("Unable to sign VNPay request", exception);
        }
    }
}
