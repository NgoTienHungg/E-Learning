package com.elearning.course.dto.response;

import lombok.*;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class QuizAttemptHistoryResponse {
    private String attemptId;
    private int correctCount;
    private int incorrectCount;
    private int unansweredCount;
    private int totalQuestions;
    private BigDecimal scorePercentage;
    private int elapsedSeconds;
    private OffsetDateTime submittedAt;
}
