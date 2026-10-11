package com.elearning.course.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ChapterCreationRequest {
    @NotBlank(message = "Title is required")
    private String title;

    private Integer orderIndex;
}
