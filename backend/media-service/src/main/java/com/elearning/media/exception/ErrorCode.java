package com.elearning.media.exception;

import lombok.Getter;

@Getter
public enum ErrorCode {
    FILE_EMPTY(400, "File cannot be empty"),
    FILE_STORAGE_FAILED(500, "Failed to upload file to storage"),
    FILE_NOT_FOUND(404, "File not found"),
    FILE_DELETE_FAILED(500, "Failed to delete file from storage"),
    PRESIGNED_URL_FAILED(500, "Failed to generate presigned URL"),
    INVALID_FILE_TYPE(400, "Unsupported file format");

    private final int code;
    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }
}
