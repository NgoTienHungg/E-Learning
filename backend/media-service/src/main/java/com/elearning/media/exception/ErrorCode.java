package com.elearning.media.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum ErrorCode {
    UNCATEGORIZED_EXCEPTION(9999, "Lỗi chưa được phân loại", HttpStatus.INTERNAL_SERVER_ERROR),

    FILE_EMPTY(4001, "Tệp không được để trống", HttpStatus.BAD_REQUEST),
    FILE_STORAGE_FAILED(4002, "Không thể tải tệp lên hệ thống lưu trữ", HttpStatus.INTERNAL_SERVER_ERROR),
    FILE_NOT_FOUND(4003, "Không tìm thấy tệp", HttpStatus.NOT_FOUND),
    FILE_DELETE_FAILED(4004, "Không thể xóa tệp khỏi hệ thống lưu trữ", HttpStatus.INTERNAL_SERVER_ERROR),
    PRESIGNED_URL_FAILED(4005, "Không thể tạo đường dẫn truy cập tệp", HttpStatus.INTERNAL_SERVER_ERROR),
    INVALID_FILE_TYPE(4006, "Định dạng tệp không được hỗ trợ", HttpStatus.BAD_REQUEST),
    FILE_SIZE_EXCEEDED(4007, "Kích thước tệp vượt quá giới hạn cho phép", HttpStatus.BAD_REQUEST);

    ErrorCode(int code, String message, HttpStatus httpStatusCode) {
        this.code = code;
        this.message = message;
        this.HttpStatusCode = httpStatusCode;
    }

    private final int code;
    private final String message;
    private final HttpStatus HttpStatusCode;
}
