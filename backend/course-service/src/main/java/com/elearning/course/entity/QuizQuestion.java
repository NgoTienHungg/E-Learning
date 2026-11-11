package com.elearning.course.entity;

import com.elearning.course.enums.QuizDifficulty;
import com.elearning.course.enums.QuizQuestionType;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "quiz_questions")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class QuizQuestion {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(columnDefinition = "VARCHAR(36)")
    private String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lesson_id", nullable = false)
    private Lesson lesson;

    @Column(name = "order_index", nullable = false)
    private Integer orderIndex;

    @Column(name = "question_text", nullable = false, length = 2000)
    private String questionText;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private QuizDifficulty difficulty;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private QuizQuestionType type;

    @Column(name = "answer_a", nullable = false, length = 1000)
    private String answerA;

    @Column(name = "answer_b", nullable = false, length = 1000)
    private String answerB;

    @Column(name = "answer_c", nullable = false, length = 1000)
    private String answerC;

    @Column(name = "answer_d", nullable = false, length = 1000)
    private String answerD;

    @Column(name = "correct_answers", nullable = false, length = 7)
    private String correctAnswers;
}
