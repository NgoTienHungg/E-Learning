package com.elearning.paymentservice.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CourseCatalogResponse {
    private String id;
    private String title;
    private String teacherId;
    private BigDecimal price;
    private Boolean isFree;
    private String publishStatus;
}
