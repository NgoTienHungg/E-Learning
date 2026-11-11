package com.elearning.course.dto.response;

import lombok.*;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class QuizAttemptResponse {
    private String attemptId;
    private LocalDateTime startedAt;
    private OffsetDateTime expiresAt;
    private int timeLimitSeconds;
    private List<QuizQuestionForStudentResponse> questions;
}
