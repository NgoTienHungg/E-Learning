package com.elearning.course.dto.request;

import com.elearning.course.enums.PublishStatus;
import jakarta.validation.constraints.NotNull;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CoursePublishRequest {
    @NotNull(message = "Publish status is required")
    private PublishStatus status;
}
