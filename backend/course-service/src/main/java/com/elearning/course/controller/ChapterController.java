package com.elearning.course.controller;

import com.elearning.course.dto.request.ChapterCreationRequest;
import com.elearning.course.dto.request.ChapterUpdateRequest;
import com.elearning.course.dto.request.ReorderRequest;
import com.elearning.course.dto.response.ChapterResponse;
import com.elearning.course.security.AuthenticatedUserId;
import com.elearning.course.service.ChapterService;
import elearning.common.dto.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class ChapterController {

    private final ChapterService chapterService;

    @PostMapping("/courses/{courseId}/chapters")
    public ApiResponse<ChapterResponse> createChapter(
            @PathVariable String courseId,
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody @Valid ChapterCreationRequest request) {

        ChapterResponse response = chapterService.createChapter(
                courseId, request, AuthenticatedUserId.from(jwt));
        return ApiResponse.<ChapterResponse>builder()
                .code(200)
                .data(response)
                .message("Chapter created successfully")
                .build();
    }

    @PutMapping("/chapters/{chapterId}")
    public ApiResponse<ChapterResponse> updateChapter(
            @PathVariable String chapterId,
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody ChapterUpdateRequest request) {

        ChapterResponse response = chapterService.updateChapter(
                chapterId, request, AuthenticatedUserId.from(jwt));
        return ApiResponse.<ChapterResponse>builder()
                .code(200)
                .data(response)
                .message("Chapter updated successfully")
                .build();
    }

    @PatchMapping("/chapters/{chapterId}/reorder")
    public ApiResponse<ChapterResponse> reorderChapter(
            @PathVariable String chapterId,
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody @Valid ReorderRequest request) {

        ChapterResponse response = chapterService.reorderChapter(
                chapterId, request.getNewOrderIndex(), AuthenticatedUserId.from(jwt));
        return ApiResponse.<ChapterResponse>builder()
                .code(200)
                .data(response)
                .message("Chapter reordered successfully")
                .build();
    }

    @DeleteMapping("/chapters/{chapterId}")
    public ApiResponse<Void> deleteChapter(
            @PathVariable String chapterId,
            @AuthenticationPrincipal Jwt jwt) {

        chapterService.deleteChapter(chapterId, AuthenticatedUserId.from(jwt));
        return ApiResponse.<Void>builder()
                .code(200)
                .message("Chapter deleted successfully")
                .build();
    }
}
