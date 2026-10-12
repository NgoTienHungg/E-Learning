package com.elearning.course.controller;

import com.elearning.course.dto.request.LessonCreationRequest;
import com.elearning.course.dto.request.LessonUpdateRequest;
import com.elearning.course.dto.request.ReorderRequest;
import com.elearning.course.dto.response.LessonResponse;
import com.elearning.course.security.AuthenticatedUserId;
import com.elearning.course.service.LessonService;
import elearning.common.dto.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class LessonController {

    private final LessonService lessonService;

    @PostMapping("/chapters/{chapterId}/lessons")
    public ApiResponse<LessonResponse> createLesson(
            @PathVariable String chapterId,
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody @Valid LessonCreationRequest request) {

        LessonResponse response = lessonService.createLesson(
                chapterId, request, AuthenticatedUserId.from(jwt));
        return ApiResponse.<LessonResponse>builder()
                .code(200)
                .data(response)
                .message("Lesson created successfully")
                .build();
    }

    @GetMapping("/lessons/{lessonId}")
    public ApiResponse<LessonResponse> getLesson(@PathVariable String lessonId) {
        LessonResponse response = lessonService.getLessonById(lessonId);
        return ApiResponse.<LessonResponse>builder()
                .code(200)
                .data(response)
                .message("Get lesson successfully")
                .build();
    }

    @PutMapping("/lessons/{lessonId}")
    public ApiResponse<LessonResponse> updateLesson(
            @PathVariable String lessonId,
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody LessonUpdateRequest request) {

        LessonResponse response = lessonService.updateLesson(
                lessonId, request, AuthenticatedUserId.from(jwt));
        return ApiResponse.<LessonResponse>builder()
                .code(200)
                .data(response)
                .message("Lesson updated successfully")
                .build();
    }

    @PatchMapping("/lessons/{lessonId}/reorder")
    public ApiResponse<LessonResponse> reorderLesson(
            @PathVariable String lessonId,
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody @Valid ReorderRequest request) {

        LessonResponse response = lessonService.reorderLesson(
                lessonId, request.getNewOrderIndex(), AuthenticatedUserId.from(jwt));
        return ApiResponse.<LessonResponse>builder()
                .code(200)
                .data(response)
                .message("Lesson reordered successfully")
                .build();
    }

    @DeleteMapping("/lessons/{lessonId}")
    public ApiResponse<Void> deleteLesson(
            @PathVariable String lessonId,
            @AuthenticationPrincipal Jwt jwt) {

        lessonService.deleteLesson(lessonId, AuthenticatedUserId.from(jwt));
        return ApiResponse.<Void>builder()
                .code(200)
                .message("Lesson deleted successfully")
                .build();
    }
}
