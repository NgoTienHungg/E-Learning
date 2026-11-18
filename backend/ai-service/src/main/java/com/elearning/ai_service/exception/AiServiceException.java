package com.elearning.ai_service.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

@Getter
public class AiServiceException extends RuntimeException {

    private final HttpStatus status;

    public AiServiceException(String message) {
        super(message);
        this.status = HttpStatus.INTERNAL_SERVER_ERROR;
    }

    public AiServiceException(String message, HttpStatus status) {
        super(message);
        this.status = status;
    }

    public AiServiceException(String message, Throwable cause, HttpStatus status) {
        super(message, cause);
        this.status = status;
    }
}
