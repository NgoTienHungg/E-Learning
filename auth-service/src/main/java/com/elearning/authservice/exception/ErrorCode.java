package com.elearning.authservice.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;

@Getter
public enum ErrorCode {
    UNCATEGORIZED_EXCEPTION(9999, "Lỗi chưa được phân loại", HttpStatus.INTERNAL_SERVER_ERROR),

    UNAUTHENTICATED(1001, "Chưa xác thực danh tính", HttpStatus.UNAUTHORIZED),
    UNAUTHORIZED(1002, "Bạn không có quyền thực hiện hành động này", HttpStatus.FORBIDDEN),

    USER_NOT_EXISTED(2002, "Không tìm thấy người dùng", HttpStatus.NOT_FOUND);

    ErrorCode(int code, String message, HttpStatus  httpStatusCode) {
        this.code = code;
        this.message = message;
        this.HttpStatusCode = httpStatusCode;
    }

    private int code;
    private String message;
    private HttpStatus  HttpStatusCode;
}