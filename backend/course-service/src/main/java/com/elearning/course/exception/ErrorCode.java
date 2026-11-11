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
    CANNOT_PUBLISH_EMPTY_COURSE(400, "Course must have at least one chapter and all chapters must contain at least one lesson to be published"),
    ENROLLMENT_NOT_FOUND(404, "Enrollment not found"),
    ALREADY_ENROLLED(400, "Student is already enrolled in this course"),
    NOT_ENROLLED(403, "Student is not enrolled in this course"),
    COURSE_NOT_PUBLISHED(400, "Cannot enroll in a course that is not published"),
    PAYMENT_REQUIRED(402, "Paid courses must be purchased through the payment service"),
    INVALID_COURSE_PRICE(400, "Paid course price must be greater than 0"),
    LESSON_NOT_IN_COURSE(400, "Lesson does not belong to the enrolled course");

    private final int code;
    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }
}
