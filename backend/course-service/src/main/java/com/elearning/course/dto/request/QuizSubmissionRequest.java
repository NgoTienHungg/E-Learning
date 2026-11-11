package com.elearning.course.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class QuizSubmissionRequest {
    @NotBlank
    private String attemptId;

    @NotNull
    @Valid
    private List<Answer> answers;

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Answer {
        @NotNull
        private String questionId;
        @NotNull
        private List<String> selectedAnswers;
    }
}
