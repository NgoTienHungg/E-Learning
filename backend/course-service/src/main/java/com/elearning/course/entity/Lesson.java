package com.elearning.course.entity;

import com.elearning.course.enums.LessonType;
import com.elearning.course.enums.VideoStatus;
import jakarta.persistence.*;
import lombok.*;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "lessons")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Lesson {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(columnDefinition = "VARCHAR(36)")
    private String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "chapter_id", nullable = false)
    private Chapter chapter;

    @Column(nullable = false)
    private String title;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    @Builder.Default
    private LessonType type = LessonType.VIDEO;

    @Column(name = "video_url", length = 500)
    private String videoUrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "video_status", length = 20)
    private VideoStatus videoStatus;

    @Column(name = "document_url", length = 500)
    private String documentUrl;

    @Column(nullable = false)
    @Builder.Default
    private Integer duration = 0; // Giây

    @Column(name = "quiz_question_count", nullable = false)
    @Builder.Default
    private Integer quizQuestionCount = 10;

    @Column(name = "order_index", nullable = false)
    private Integer orderIndex;

    @Column(name = "is_preview", nullable = false)
    @Builder.Default
    private Boolean isPreview = false;

    @Column(name = "allow_seeking", nullable = false)
    @Builder.Default
    private Boolean allowSeeking = true;

    @OneToMany(mappedBy = "lesson", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id ASC")
    @Builder.Default
    private List<QuizQuestion> quizQuestions = new ArrayList<>();

    public boolean isVideoReady() {
        if (type != LessonType.VIDEO) {
            return true;
        }
        if (videoStatus == VideoStatus.READY) {
            return true;
        }
        return videoStatus == null && videoUrl != null && !videoUrl.isBlank();
    }
}
