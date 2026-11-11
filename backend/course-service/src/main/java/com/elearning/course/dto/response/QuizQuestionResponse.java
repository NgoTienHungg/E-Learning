package com.elearning.course.dto.response;

import com.elearning.course.enums.QuizDifficulty;
import com.elearning.course.enums.QuizQuestionType;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class QuizQuestionResponse {
    private String id;
    private String questionText;
    private QuizDifficulty difficulty;
    private QuizQuestionType type;
    private String answerA;
    private String answerB;
    private String answerC;
    private String answerD;
    private String correctAnswers;
}
