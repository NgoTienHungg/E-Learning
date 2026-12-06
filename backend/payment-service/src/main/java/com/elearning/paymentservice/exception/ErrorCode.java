package com.elearning.paymentservice.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum ErrorCode {
    INVALID_REQUEST(400, "Yêu cầu không hợp lệ", HttpStatus.BAD_REQUEST),
    UNAUTHENTICATED(401, "Vui lòng đăng nhập để tiếp tục", HttpStatus.UNAUTHORIZED),
    FORBIDDEN(403, "Bạn không có quyền thực hiện thao tác này", HttpStatus.FORBIDDEN),
    RESOURCE_NOT_FOUND(404, "Không tìm thấy dữ liệu yêu cầu", HttpStatus.NOT_FOUND),
    CONFLICT(409, "Yêu cầu không phù hợp với trạng thái hiện tại", HttpStatus.CONFLICT),
    UPSTREAM_SERVICE_ERROR(502, "Dịch vụ phụ thuộc phản hồi không hợp lệ", HttpStatus.BAD_GATEWAY),
    SERVICE_UNAVAILABLE(503, "Dịch vụ thanh toán hiện không khả dụng", HttpStatus.SERVICE_UNAVAILABLE),
    INTERNAL_SERVER_ERROR(500, "Đã xảy ra lỗi nội bộ. Vui lòng thử lại sau.", HttpStatus.INTERNAL_SERVER_ERROR);

    private final int code;
    private final String message;
    private final HttpStatus httpStatusCode;

    ErrorCode(int code, String message, HttpStatus httpStatusCode) {
        this.code = code;
        this.message = message;
        this.httpStatusCode = httpStatusCode;
    }
}
