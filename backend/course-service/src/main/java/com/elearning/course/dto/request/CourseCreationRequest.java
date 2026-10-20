package com.elearning.course.dto.request;

import com.elearning.course.enums.CourseLevel;
import jakarta.validation.constraints.NotBlank;
import lombok.*;

import java.math.BigDecimal;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CourseCreationRequest {
    @NotBlank(message = "Title is required")
    private String title;
    private String description;
    private String thumbnailUrl;
    private CourseLevel level;
    private List<String> tags;
    private Boolean isFree;
    private BigDecimal price;
    private Boolean allowSeeking;
}
