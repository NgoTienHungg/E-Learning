package com.elearning.course.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "quiz_attempts")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class QuizAttempt {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(columnDefinition = "VARCHAR(36)")
    private String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lesson_id", nullable = false)
    private Lesson lesson;

    @Column(name = "student_id", nullable = false, length = 36)
    private String studentId;

    @Column(name = "question_snapshot", nullable = false, columnDefinition = "TEXT")
    private String questionSnapshot;

    @Column(name = "started_at", nullable = false)
    private LocalDateTime startedAt;

    @Column(name = "time_limit_seconds", nullable = false)
    private Integer timeLimitSeconds;

    @Column(name = "submitted_at")
    private LocalDateTime submittedAt;

    @Column(name = "elapsed_seconds")
    private Integer elapsedSeconds;

    @Column(name = "correct_count")
    private Integer correctCount;

    @Column(name = "incorrect_count")
    private Integer incorrectCount;

    @Column(name = "unanswered_count")
    private Integer unansweredCount;

    @Column(name = "score_percentage")
    private BigDecimal scorePercentage;
}
