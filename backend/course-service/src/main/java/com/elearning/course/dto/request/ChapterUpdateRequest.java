package com.elearning.course.dto.request;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ChapterUpdateRequest {
    private String title;
    private Integer orderIndex;
}
