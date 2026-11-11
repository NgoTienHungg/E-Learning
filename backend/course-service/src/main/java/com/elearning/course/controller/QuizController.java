package com.elearning.course.controller;

import com.elearning.course.dto.request.QuizQuestionRequest;
import com.elearning.course.dto.request.QuizSubmissionRequest;
import com.elearning.course.dto.response.QuizQuestionResponse;
import com.elearning.course.dto.response.QuizAttemptHistoryResponse;
import com.elearning.course.dto.response.QuizAttemptResponse;
import com.elearning.course.dto.response.QuizSubmissionResponse;
import com.elearning.course.security.AuthenticatedUserId;
import com.elearning.course.service.QuizService;
import elearning.common.dto.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class QuizController {
    private final QuizService quizService;

    @GetMapping("/lessons/{lessonId}/quiz/questions")
    public ApiResponse<List<QuizQuestionResponse>> getQuestions(
            @PathVariable String lessonId, @AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.<List<QuizQuestionResponse>>builder()
                .code(200).data(quizService.getTeacherQuestions(lessonId, AuthenticatedUserId.from(jwt)))
                .message("Quiz questions loaded").build();
    }

    @PostMapping("/lessons/{lessonId}/quiz/questions")
    public ApiResponse<QuizQuestionResponse> createQuestion(
            @PathVariable String lessonId, @AuthenticationPrincipal Jwt jwt,
            @RequestBody @Valid QuizQuestionRequest request) {
        return ApiResponse.<QuizQuestionResponse>builder()
                .code(200).data(quizService.createQuestion(lessonId, request, AuthenticatedUserId.from(jwt)))
                .message("Quiz question created").build();
    }

    @PutMapping("/lessons/{lessonId}/quiz/questions/{questionId}")
    public ApiResponse<QuizQuestionResponse> updateQuestion(
            @PathVariable String lessonId, @PathVariable String questionId,
            @AuthenticationPrincipal Jwt jwt, @RequestBody @Valid QuizQuestionRequest request) {
        return ApiResponse.<QuizQuestionResponse>builder()
                .code(200).data(quizService.updateQuestion(
                        lessonId, questionId, request, AuthenticatedUserId.from(jwt)))
                .message("Quiz question updated").build();
    }

    @DeleteMapping("/lessons/{lessonId}/quiz/questions/{questionId}")
    public ApiResponse<Void> deleteQuestion(
            @PathVariable String lessonId, @PathVariable String questionId, @AuthenticationPrincipal Jwt jwt) {
        quizService.deleteQuestion(lessonId, questionId, AuthenticatedUserId.from(jwt));
        return ApiResponse.<Void>builder().code(200).message("Quiz question deleted").build();
    }

    @DeleteMapping("/lessons/{lessonId}/quiz/questions")
    public ApiResponse<Void> deleteAllQuestions(
            @PathVariable String lessonId, @AuthenticationPrincipal Jwt jwt) {
        quizService.deleteAllQuestions(lessonId, AuthenticatedUserId.from(jwt));
        return ApiResponse.<Void>builder().code(200).message("Quiz questions deleted").build();
    }

    @GetMapping("/lessons/{lessonId}/quiz/template")
    public ResponseEntity<byte[]> downloadTemplate(@PathVariable String lessonId, @AuthenticationPrincipal Jwt jwt) {
        quizService.getTeacherQuestions(lessonId, AuthenticatedUserId.from(jwt));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"quiz-template.xlsx\"")
                .contentType(MediaType.parseMediaType(
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(quizService.createTemplate());
    }

    @PostMapping(value = "/lessons/{lessonId}/quiz/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<List<QuizQuestionResponse>> importQuestions(
            @PathVariable String lessonId, @AuthenticationPrincipal Jwt jwt,
            @RequestPart("file") MultipartFile file) {
        return ApiResponse.<List<QuizQuestionResponse>>builder()
                .code(200).data(quizService.importQuestions(
                        lessonId, file, AuthenticatedUserId.from(jwt)))
                .message("Quiz questions imported").build();
    }

    @PostMapping("/enrollments/lessons/{lessonId}/quiz/attempts")
    public ApiResponse<QuizAttemptResponse> startStudentQuiz(
            @PathVariable String lessonId, @AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.<QuizAttemptResponse>builder()
                .code(200).data(quizService.startStudentQuiz(lessonId, AuthenticatedUserId.from(jwt)))
                .message("Quiz attempt started").build();
    }

    @GetMapping("/enrollments/lessons/{lessonId}/quiz/history")
    public ApiResponse<List<QuizAttemptHistoryResponse>> getStudentQuizHistory(
            @PathVariable String lessonId, @AuthenticationPrincipal Jwt jwt) {
        return ApiResponse.<List<QuizAttemptHistoryResponse>>builder()
                .code(200).data(quizService.getStudentQuizHistory(lessonId, AuthenticatedUserId.from(jwt)))
                .message("Quiz history loaded").build();
    }

    @PostMapping("/enrollments/lessons/{lessonId}/quiz/submit")
    public ApiResponse<QuizSubmissionResponse> submitAnswers(
            @PathVariable String lessonId, @AuthenticationPrincipal Jwt jwt,
            @RequestBody @Valid QuizSubmissionRequest request) {
        return ApiResponse.<QuizSubmissionResponse>builder()
                .code(200).data(quizService.submitAnswers(
                        lessonId, request, AuthenticatedUserId.from(jwt)))
                .message("Quiz submitted").build();
    }
}
