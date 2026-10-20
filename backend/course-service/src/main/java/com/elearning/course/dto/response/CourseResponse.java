package com.elearning.course.dto.response;

import com.elearning.course.enums.CourseLevel;
import com.elearning.course.enums.PublishStatus;
import lombok.*;

import java.math.BigDecimal;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CourseResponse {
    private String id;
    private String teacherId;
    private String title;
    private String description;
    private String thumbnailUrl;
    private String createdAt;
    private String updatedAt;
    private CourseLevel level;
    private List<String> tags;
    private Boolean isFree;
    private BigDecimal price;
    private Boolean allowSeeking;
    private PublishStatus publishStatus;
}
