package com.elearning.course.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReorderRequest {
    @NotNull(message = "New order index is required")
    @Min(value = 1, message = "Order index must be at least 1")
    private Integer newOrderIndex;
}
