package com.elearning.course.exception;

import elearning.common.dto.ApiResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

        @ExceptionHandler(AppException.class)
        public ResponseEntity<ApiResponse<Void>> handleAppException(AppException ex) {
                ErrorCode errorCode = ex.getErrorCode();
                ApiResponse<Void> response = ApiResponse.<Void>builder()
                                .code(errorCode.getCode())
                                .message(ex.getMessage())
                                .build();

                HttpStatus status = errorCode.getHttpStatusCode() != null
                                ? errorCode.getHttpStatusCode()
                                : HttpStatus.BAD_REQUEST;

                return ResponseEntity.status(status).body(response);
        }

        @ExceptionHandler(MethodArgumentNotValidException.class)
        public ResponseEntity<ApiResponse<Void>> handleValidationException(MethodArgumentNotValidException ex) {
                String errorMessage = ex.getBindingResult().getFieldErrors().stream()
                                .findFirst()
                                .map(err -> err.getDefaultMessage() != null ? err.getDefaultMessage()
                                                : "Validation error")
                                .orElse("Validation error");

                ApiResponse<Void> response = ApiResponse.<Void>builder()
                                .code(ErrorCode.INVALID_DATA.getCode())
                                .message(errorMessage)
                                .build();

                return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
        }

        @ExceptionHandler(ResponseStatusException.class)
        public ResponseEntity<ApiResponse<Void>> handleResponseStatusException(ResponseStatusException ex) {
                int status = ex.getStatusCode().value();
                ApiResponse<Void> response = ApiResponse.<Void>builder()
                                .code(status)
                                .message(ex.getReason() == null ? "Request failed" : ex.getReason())
                                .build();
                return ResponseEntity.status(status).body(response);
        }

        @ExceptionHandler(Exception.class)
        public ResponseEntity<ApiResponse<Void>> handleGenericException(Exception ex) {
                log.error("Unhandled exception: ", ex);
                ApiResponse<Void> response = ApiResponse.<Void>builder()
                                .code(500)
                                .message("Internal server error: " + ex.getMessage())
                                .build();

                return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
        }
}
