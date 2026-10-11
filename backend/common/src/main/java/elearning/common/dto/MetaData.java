package elearning.common.dto;

import jakarta.validation.constraints.Min;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class MetaData {

    @Min(value = 0, message = "Total pages cannot be negative")
    private int totalPages;
    @Min(value = 0, message = "Current page cannot be negative")
    private int currentPage;
    private long pageSize;
    private long totalItems;
}
