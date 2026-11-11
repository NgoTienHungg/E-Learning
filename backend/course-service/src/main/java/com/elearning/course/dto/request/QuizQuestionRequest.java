package com.elearning.course.dto.request;

import com.elearning.course.enums.QuizDifficulty;
import com.elearning.course.enums.QuizQuestionType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class QuizQuestionRequest {
    @NotBlank
    private String questionText;
    @NotNull
    private QuizDifficulty difficulty;
    @NotNull
    private QuizQuestionType type;
    @NotBlank
    private String answerA;
    @NotBlank
    private String answerB;
    @NotBlank
    private String answerC;
    @NotBlank
    private String answerD;
    @NotBlank
    private String correctAnswers;
}
