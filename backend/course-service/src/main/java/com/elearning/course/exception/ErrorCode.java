package com.elearning.course.exception;

import lombok.Getter;

@Getter
public enum ErrorCode {
    COURSE_NOT_FOUND(404, "Course not found"),
    CHAPTER_NOT_FOUND(404, "Chapter not found"),
    LESSON_NOT_FOUND(404, "Lesson not found"),
    REVIEW_NOT_FOUND(404, "Review not found"),
    UNAUTHORIZED_ACTION(403, "You do not have permission to perform this action"),
    ALREADY_REVIEWED(400, "You have already reviewed this course"),
    INVALID_DATA(400, "Invalid data provided"),
    CANNOT_PUBLISH_EMPTY_COURSE(400, "Course must have at least one chapter and lesson to be published");

    private final int code;
    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }
}
