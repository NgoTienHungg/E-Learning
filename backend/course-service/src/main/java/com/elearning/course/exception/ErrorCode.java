package com.elearning.course.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public enum ErrorCode {
    COURSE_NOT_FOUND(3001, "Không tìm thấy khóa học", HttpStatus.NOT_FOUND),
    CHAPTER_NOT_FOUND(3002, "Không tìm thấy chương học", HttpStatus.NOT_FOUND),
    LESSON_NOT_FOUND(3003, "Không tìm thấy bài học", HttpStatus.NOT_FOUND),
    REVIEW_NOT_FOUND(3004, "Không tìm thấy đánh giá", HttpStatus.NOT_FOUND),
    UNAUTHORIZED_ACTION(3005, "Bạn không có quyền thực hiện hành động này", HttpStatus.FORBIDDEN),
    ALREADY_REVIEWED(3006, "Bạn đã đánh giá khóa học này rồi", HttpStatus.BAD_REQUEST),
    INVALID_DATA(3007, "Dữ liệu cung cấp không hợp lệ", HttpStatus.BAD_REQUEST),
    CANNOT_PUBLISH_EMPTY_COURSE(3008, "Khóa học phải có ít nhất 1 chương và mỗi chương phải có ít nhất 1 bài học để phát hành", HttpStatus.BAD_REQUEST),
    ENROLLMENT_NOT_FOUND(3009, "Không tìm thấy thông tin đăng ký khóa học", HttpStatus.NOT_FOUND),
    ALREADY_ENROLLED(3010, "Học viên đã đăng ký khóa học này rồi", HttpStatus.BAD_REQUEST),
    NOT_ENROLLED(3011, "Học viên chưa đăng ký khóa học này", HttpStatus.FORBIDDEN),
    COURSE_NOT_PUBLISHED(3012, "Không thể đăng ký khóa học chưa được phát hành", HttpStatus.BAD_REQUEST),
    PAYMENT_REQUIRED(3013, "Khóa học trả phí cần được thanh toán qua dịch vụ thanh toán", HttpStatus.PAYMENT_REQUIRED),
    INVALID_COURSE_PRICE(3014, "Giá khóa học trả phí phải lớn hơn 0", HttpStatus.BAD_REQUEST),
    LESSON_NOT_IN_COURSE(3015, "Bài học không thuộc khóa học đã đăng ký", HttpStatus.BAD_REQUEST);

    private final int code;
    private final String message;
    private final HttpStatus httpStatusCode;

    ErrorCode(int code, String message, HttpStatus httpStatusCode) {
        this.code = code;
        this.message = message;
        this.httpStatusCode = httpStatusCode;
    }
}
