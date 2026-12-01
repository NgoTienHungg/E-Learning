package com.elearning.authservice.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;

@Getter
public enum ErrorCode {
    UNCATEGORIZED_EXCEPTION(9999, "Lỗi chưa được phân loại", HttpStatus.INTERNAL_SERVER_ERROR),

    UNAUTHENTICATED(1001, "Chưa xác thực danh tính", HttpStatus.UNAUTHORIZED),
    UNAUTHORIZED(1002, "Bạn không có quyền thực hiện hành động này", HttpStatus.FORBIDDEN),

    USER_NOT_EXISTED(2002, "Không tìm thấy người dùng", HttpStatus.NOT_FOUND),
    INVALID_AVATAR(2003, "Ảnh đại diện không hợp lệ", HttpStatus.BAD_REQUEST),
    AVATAR_NOT_FOUND(2004, "Không tìm thấy ảnh đại diện", HttpStatus.NOT_FOUND),
    AVATAR_STORAGE_FAILED(2005, "Không thể xử lý ảnh đại diện", HttpStatus.BAD_GATEWAY),
    INVALID_PAGINATION(2006, "Thông tin phân trang không hợp lệ", HttpStatus.BAD_REQUEST),
    INVALID_REQUEST(2007, "Dữ liệu gửi lên không hợp lệ", HttpStatus.BAD_REQUEST),
    ACCOUNT_LOCKED(2008, "Tài khoản của bạn đã bị khóa trong hệ thống", HttpStatus.FORBIDDEN),
    ADMIN_ACCOUNT_CANNOT_BE_LOCKED(2009, "Không thể khóa tài khoản quản trị viên", HttpStatus.BAD_REQUEST);

    ErrorCode(int code, String message, HttpStatus  httpStatusCode) {
        this.code = code;
        this.message = message;
        this.HttpStatusCode = httpStatusCode;
    }

    private int code;
    private String message;
    private HttpStatus  HttpStatusCode;
}